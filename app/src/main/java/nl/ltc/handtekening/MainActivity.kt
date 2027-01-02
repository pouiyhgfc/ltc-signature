package nl.ltc.handtekening

import android.app.Application
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.Bundle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import nl.ltc.deel.Balk
import nl.ltc.deel.UpdateRegel
import nl.ltc.deel.Document
import nl.ltc.deel.HoofdKnop
import nl.ltc.deel.Kop
import nl.ltc.deel.Kopje
import nl.ltc.deel.LtcActivity
import nl.ltc.deel.LtcKleuren
import nl.ltc.deel.MenuBlad
import nl.ltc.deel.MenuRegel
import nl.ltc.deel.Rij
import nl.ltc.deel.StilleKnop
import nl.ltc.deel.Uitleg
import nl.ltc.deel.UpdateInstelling
import nl.ltc.deel.VolScherm
import nl.ltc.deel.deel
import nl.ltc.deel.document
import nl.ltc.deel.leesDocument
import nl.ltc.deel.meld
import nl.ltc.deel.momentTekst
import nl.ltc.deel.toonLtc
import nl.ltc.deel.R as Deel

class MainActivity : LtcActivity() {
    private var gekregen by mutableStateOf<Uri?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (savedInstanceState == null) gekregen = intent.document()
        toonLtc { HandtekeningApp(gekregen, onGehad = { gekregen = null }) }
    }
}

class HandtekeningModel(app: Application) : AndroidViewModel(app) {
    private val kast = Handtekeningen(app)
    var handtekeningen by mutableStateOf<List<File>>(emptyList())
        private set
    var getekend by mutableStateOf<List<Document>>(emptyList())
        private set
    var open by mutableStateOf<Document?>(null)
    var klaar by mutableStateOf<Document?>(null)

    init { ververs() }

    fun ververs() {
        viewModelScope.launch {
            handtekeningen = withContext(Dispatchers.IO) { kast.alle() }
            getekend = withContext(Dispatchers.IO) { getApplication<Application>().getekend() }
        }
    }

    fun open(uri: Uri) {
        klaar = null
        viewModelScope.launch { open = withContext(Dispatchers.IO) { getApplication<Application>().leesDocument(uri) } }
    }

    fun bewaar(beeld: Bitmap, daarna: (File) -> Unit = {}) {
        viewModelScope.launch {
            val bestand = withContext(Dispatchers.IO) { kast.bewaar(beeld) }
            ververs()
            daarna(bestand)
        }
    }

    /** Geeft terug hoe je hem weer terugzet. */
    fun gooiWeg(wat: File): () -> Unit {
        val inhoud = wat.readBytes()
        kast.gooiWeg(wat)
        ververs()
        return { kast.zetTerug(wat, inhoud); ververs() }
    }
}

fun Context.toonPdf(wat: Document) {
    val vraag = Intent(Intent.ACTION_VIEW).setDataAndType(wat.uri, PDF).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    // liefst onze eigen lezer, anders wat er is
    runCatching { startActivity(Intent(vraag).setPackage("nl.ltc.pdf")) }.onFailure { startActivity(Intent.createChooser(vraag, null)) }
}

@Composable
private fun HandtekeningApp(gekregen: Uri?, onGehad: () -> Unit, model: HandtekeningModel = viewModel()) {
    val context = LocalContext.current
    var tekent by remember { mutableStateOf(false) }
    var instellingen by remember { mutableStateOf(false) }
    var menu by remember { mutableStateOf<File?>(null) }
    var weg by remember { mutableStateOf<(() -> Unit)?>(null) }
    val kies = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { if (it != null) model.open(it) }
    LaunchedEffect(gekregen) { if (gekregen != null) { model.open(gekregen); onGehad() } }
    LaunchedEffect(weg) { if (weg != null) { delay(8_000); weg = null } }

    Box(Modifier.fillMaxSize().background(LtcKleuren.vlak0)) {
        Column {
            Kop("Signature") { nl.ltc.deel.Knop(Deel.drawable.ic_instellingen, "Settings", { instellingen = true }) }
            UpdateRegel()
            LazyColumn(contentPadding = PaddingValues(bottom = 90.dp)) {
                item { HoofdKnop("Choose PDF", { runCatching { kies.launch(arrayOf(PDF)) }.onFailure { context.meld("This phone has no file picker") } }, Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 8.dp)) }
                item {
                    Kopje("Your signatures")
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp), contentPadding = PaddingValues(horizontal = 18.dp, vertical = 4.dp)) {
                        item { NieuweKaart { tekent = true } }
                        items(model.handtekeningen, key = { it.name }) { HandtekeningKaart(it) { menu = it } }
                    }
                }
                item { Kopje("Signed") }
                if (model.getekend.isEmpty()) item { Uitleg("What you sign shows up here and in Downloads, in the folder LTC Signed. The original stays as it is.", Modifier.padding(horizontal = 18.dp)) }
                items(model.getekend, key = { it.uri.toString() }) { pdf ->
                    Rij(
                        pdf.titel, momentTekst(pdf.gewijzigd), { context.toonPdf(pdf) }, titelRegels = 2,
                        links = { Icon(painterResource(Deel.drawable.ic_document), null, tint = LtcKleuren.neutraal) },
                        rechts = { nl.ltc.deel.Knop(Deel.drawable.ic_delen, "Share", { context.deel(pdf.uri, PDF) }, LtcKleuren.neutraal) },
                    )
                }
            }
        }
        weg?.let { terug -> Balk("Signature deleted", "Undo", Modifier.align(Alignment.BottomCenter).navigationBarsPadding()) { terug(); weg = null } }
        model.open?.let { pdf ->
            PlaatsScherm(pdf, model, onTerug = { model.open = null }) { uit -> model.open = null; model.klaar = uit; model.ververs() }
        }
        model.klaar?.let { pdf ->
            BackHandler { model.klaar = null }
            KlaarScherm(pdf) { model.klaar = null }
        }
        if (instellingen) {
            BackHandler { instellingen = false }
            VolScherm("Settings", { instellingen = false }) { UpdateInstelling() }
        }
        if (tekent) {
            BackHandler { tekent = false }
            TekenScherm({ tekent = false }) { model.bewaar(it); tekent = false }
        }
    }
    menu?.let { wat -> MenuBlad("", { menu = null }, listOf(MenuRegel("Delete", Deel.drawable.ic_verwijderen) { weg = model.gooiWeg(wat) })) }
}

@Composable
fun NieuweKaart(onClick: () -> Unit) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
        modifier = Modifier.width(120.dp).height(92.dp).clip(RoundedCornerShape(14.dp)).background(LtcKleuren.vlak3).clickable(onClick = onClick),
    ) {
        Icon(painterResource(Deel.drawable.ic_plus), null, tint = LtcKleuren.accent)
        Text("New", style = MaterialTheme.typography.labelLarge, color = LtcKleuren.tekst)
    }
}

@Composable
fun HandtekeningKaart(bestand: File, onClick: () -> Unit) {
    val beeld by produceState<Bitmap?>(null, bestand) { value = withContext(Dispatchers.IO) { leesBeeld(bestand) } }
    Box(Modifier.width(170.dp).height(92.dp).clip(RoundedCornerShape(14.dp)).background(Color(0xFFFAFAF8)).clickable(onClick = onClick).padding(12.dp)) {
        beeld?.let { Image(it.asImageBitmap(), "Signature", contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize()) }
    }
}

@Composable
private fun KlaarScherm(pdf: Document, onSluit: () -> Unit) {
    val context = LocalContext.current
    VolScherm("", onSluit) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp, Alignment.CenterVertically), modifier = Modifier.fillMaxSize().padding(30.dp)) {
            Icon(painterResource(Deel.drawable.ic_vink), null, tint = LtcKleuren.accent, modifier = Modifier.size(64.dp))
            Text("Signed", style = MaterialTheme.typography.headlineSmall, color = LtcKleuren.tekst)
            Text(pdf.naam, style = MaterialTheme.typography.bodyLarge, color = LtcKleuren.tekst, textAlign = TextAlign.Center)
            Uitleg("Saved in Downloads, in the folder LTC Signed.", midden = true)
            HoofdKnop("Share", { context.deel(pdf.uri, PDF) }, Modifier.fillMaxWidth().padding(top = 14.dp))
            StilleKnop("View", { context.toonPdf(pdf) }, Modifier.fillMaxWidth())
        }
    }
}
