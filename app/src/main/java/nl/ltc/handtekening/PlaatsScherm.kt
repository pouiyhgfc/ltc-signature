package nl.ltc.handtekening

import android.graphics.Bitmap
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import nl.ltc.deel.Blad
import nl.ltc.deel.Document
import nl.ltc.deel.HoofdKnop
import nl.ltc.deel.Knop
import nl.ltc.deel.Kop
import nl.ltc.deel.Leeg
import nl.ltc.deel.LtcKleuren
import nl.ltc.deel.TAAL
import nl.ltc.deel.StilleKnop
import nl.ltc.deel.TekstVeld
import nl.ltc.deel.Uitleg
import nl.ltc.deel.openElders
import nl.ltc.deel.R as Deel

private val DATUM = DateTimeFormatter.ofPattern("d MMMM yyyy", TAAL)

@Composable
fun PlaatsScherm(pdf: Document, model: HandtekeningModel, onTerug: () -> Unit, onKlaar: (Document) -> Unit) {
    val context = LocalContext.current
    val werk = rememberCoroutineScope()
    var bladen by remember(pdf) { mutableStateOf<PdfBladen?>(null) }
    var kapot by remember(pdf) { mutableStateOf<String?>(null) }
    var blad by remember(pdf) { mutableIntStateOf(0) }
    var zicht by remember(pdf) { mutableStateOf<Bladzijde?>(null) }
    val stukken = remember(pdf) { mutableStateListOf<Stuk>() }
    var gekozen by remember(pdf) { mutableStateOf<Int?>(null) }
    var volgendId by remember(pdf) { mutableIntStateOf(1) }
    var kiest by remember { mutableStateOf(false) }
    var tekent by remember { mutableStateOf(false) }
    var typt by remember { mutableStateOf(false) }
    var stoppen by remember { mutableStateOf(false) }
    var bezig by remember { mutableStateOf(false) }
    var melding by remember { mutableStateOf<String?>(null) }
    var alOndertekend by remember { mutableStateOf(false) }

    LaunchedEffect(pdf) {
        withContext(Dispatchers.IO) {
            runCatching { PdfBladen(context, pdf.uri) }
                .onSuccess { bladen = it }
                .onFailure { kapot = if (it is SecurityException) "This PDF has a password. The app can't sign it." else "This PDF won't open. It may be damaged or not fully downloaded." }
        }
    }
    DisposableEffect(bladen) {
        // vasthouden welke: bij het opruimen staat in [bladen] al de volgende
        val deze = bladen
        onDispose { deze?.close() }
    }

    /** Komt midden op de bladzijde, of net onder het laatste stuk als daar al iets staat: een datum hoort bij de handtekening. */
    fun zetNeer(beeld: Bitmap, breed: Float) {
        val b = zicht?.beeld ?: return
        val hoog = breed * beeld.height / beeld.width * b.width / b.height
        val vorige = stukken.lastOrNull { it.blad == blad }?.vak
        val links = (vorige?.links ?: ((1 - breed) / 2)).coerceIn(0f, (1 - breed).coerceAtLeast(0f))
        val boven = (vorige?.let { it.boven + it.hoog + 0.012f } ?: 0.42f).coerceAtMost((1 - hoog).coerceAtLeast(0f))
        stukken.add(Stuk(volgendId, blad, beeld, Vak(links, boven, breed, hoog)))
        gekozen = volgendId++
    }
    fun zetTekst(tekst: String) {
        val punten = zicht?.punten ?: return
        val beeld = tekstBeeld(tekst)
        // 12 punts, de gewone maat van een brief
        zetNeer(beeld, (beeld.width / TEKST_MAAT * 12f / punten).coerceIn(0.03f, 0.95f))
    }
    fun bewaar(tochDoor: Boolean) {
        bezig = true
        gekozen = null
        val wat = stukken.toList()
        werk.launch {
            when (val uit = withContext(Dispatchers.IO) { context.onderteken(pdf.uri, pdf.naam, wat, tochDoor) }) {
                is Uitslag.Klaar -> onKlaar(uit.document)
                is Uitslag.Mislukt -> melding = uit.waarom
                Uitslag.AlOndertekend -> alOndertekend = true
            }
            bezig = false
        }
    }
    // tijdens het opslaan even niet: anders staat er straks een pdf waarvan je dacht dat je hem niet wilde
    val terug = { if (bezig) Unit else if (stukken.isEmpty()) onTerug() else stoppen = true }
    BackHandler { terug() }

    Column(Modifier.fillMaxSize().background(LtcKleuren.vlak0).clickable(enabled = false) {}) {
        Kop(pdf.titel, terug) { HoofdKnop("Save", { bewaar(false) }, Modifier.padding(end = 8.dp), aan = stukken.isNotEmpty() && !bezig) }
        val b = bladen
        when {
            kapot != null -> Leeg("That won't work", kapot.orEmpty(), "Open in another app") { context.openElders(pdf.uri, PDF) }
            b == null -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = LtcKleuren.accent) }
            else -> {
                BoxWithConstraints(Modifier.weight(1f).fillMaxWidth().background(LtcKleuren.vlak2).clipToBounds()) {
                    val breed = constraints.maxWidth
                    LaunchedEffect(b, blad, breed) {
                        zicht = null
                        // twee keer zo fijn als het scherm, zodat het scherp blijft als je inzoomt
                        zicht = b.lees(blad, (breed * 2).coerceAtMost(2600))
                    }
                    val z = zicht
                    if (z == null) CircularProgressIndicator(color = LtcKleuren.accent, modifier = Modifier.align(Alignment.Center))
                    else BladVlak(z.beeld, breed, constraints.maxHeight, blad, stukken.filter { it.blad == blad }, gekozen, { gekozen = it }, { id, vak ->
                        val plek = stukken.indexOfFirst { it.id == id }
                        if (plek >= 0) stukken[plek] = stukken[plek].copy(vak = vak)
                    }) { id -> stukken.removeAll { it.id == id }; gekozen = null }
                    if (bezig) Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.5f)).clickable {}, contentAlignment = Alignment.Center) { CircularProgressIndicator(color = LtcKleuren.accent) }
                }
                if (b.aantal > 1) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center, modifier = Modifier.fillMaxWidth()) {
                    Knop(Deel.drawable.ic_vorige, "Previous page", { blad--; gekozen = null }, aan = blad > 0)
                    Text("${blad + 1} of ${b.aantal}", style = MaterialTheme.typography.labelLarge, color = LtcKleuren.tekst, modifier = Modifier.padding(horizontal = 12.dp))
                    Knop(Deel.drawable.ic_volgende, "Next page", { blad++; gekozen = null }, aan = blad < b.aantal - 1)
                }
                Row(Modifier.fillMaxWidth().background(LtcKleuren.vlak1).navigationBarsPadding().padding(vertical = 6.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
                    Gereedschap(Deel.drawable.ic_handtekening, "Signature") { if (model.handtekeningen.isEmpty()) tekent = true else kiest = true }
                    Gereedschap(Deel.drawable.ic_tekst, "Text") { typt = true }
                    Gereedschap(Deel.drawable.ic_kalender, "Date") { zetTekst(DATUM.format(LocalDate.now())) }
                }
            }
        }
    }
    if (tekent) {
        BackHandler { tekent = false }
        TekenScherm({ tekent = false }) { beeld -> model.bewaar(beeld); tekent = false; zetNeer(beeld, 0.34f) }
    }
    if (kiest) Blad("Choose a signature", { kiest = false }) {
        LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp), contentPadding = PaddingValues(horizontal = 22.dp, vertical = 8.dp)) {
            items(model.handtekeningen, key = { it.name }) { bestand -> HandtekeningKaart(bestand) { kiest = false; werk.launch { withContext(Dispatchers.IO) { leesBeeld(bestand) }?.let { zetNeer(it, 0.34f) } } } }
            item { NieuweKaart { kiest = false; tekent = true } }
        }
    }
    if (typt) Blad("Text", { typt = false }) {
        var tekst by remember { mutableStateOf("") }
        val zet = { if (tekst.isNotBlank()) { typt = false; zetTekst(tekst.trim()) } }
        Column(verticalArrangement = Arrangement.spacedBy(14.dp), modifier = Modifier.padding(horizontal = 22.dp)) {
            TekstVeld(tekst, { tekst = it }, "For example your name or city", meteen = true, onKlaar = zet)
            HoofdKnop("Put on the PDF", zet, Modifier.fillMaxWidth(), aan = tekst.isNotBlank())
        }
    }
    if (stoppen) Vraag("Leave without saving?", "What you put on this PDF will be lost.", "Leave", { stoppen = false }) { onTerug() }
    if (alOndertekend) Vraag("This PDF already has a digital signature", "It becomes invalid in the copy if you add anything. The original stays as it is.", "Save anyway", { alOndertekend = false }) { bewaar(true) }
    melding?.let { tekst -> Vraag("That didn't work", tekst, null, { melding = null }) {} }
}

@Composable
private fun Vraag(titel: String, uitleg: String, ja: String?, onSluit: () -> Unit, onJa: () -> Unit) {
    Blad(titel, onSluit) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.padding(horizontal = 22.dp)) {
            Uitleg(uitleg)
            if (ja != null) HoofdKnop(ja, { onSluit(); onJa() }, Modifier.fillMaxWidth())
            StilleKnop(if (ja == null) "OK" else "Keep editing", onSluit, Modifier.fillMaxWidth())
        }
    }
}

@Composable
private fun Gereedschap(icoon: Int, naam: String, onClick: () -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.clip(CircleShape).clickable(onClick = onClick).padding(horizontal = 20.dp, vertical = 8.dp)) {
        Icon(painterResource(icoon), null, tint = LtcKleuren.accent)
        Text(naam, style = MaterialTheme.typography.labelMedium, color = LtcKleuren.tekst, textAlign = TextAlign.Center)
    }
}

/** Eén bladzijde: met twee vingers zoomen, met één vinger schuiven, en een stuk verslepen waar je het vastpakt. */
@Composable
private fun BladVlak(
    beeld: Bitmap, ruimteBreed: Int, ruimteHoog: Int, blad: Int, stukken: List<Stuk>, gekozen: Int?,
    onKies: (Int?) -> Unit, onVak: (Int, Vak) -> Unit, onWeg: (Int) -> Unit,
) {
    val passend = minOf(ruimteBreed.toFloat() / beeld.width, ruimteHoog.toFloat() / beeld.height)
    val breed = beeld.width * passend
    val hoog = beeld.height * passend
    var zoom by remember(blad) { mutableFloatStateOf(1f) }
    var schuif by remember(blad) { mutableStateOf(Offset((ruimteBreed - breed) / 2, (ruimteHoog - hoog) / 2)) }
    fun binnen(plek: Offset, z: Float): Offset {
        fun as1(p: Float, ruimte: Float, maat: Float) = if (maat <= ruimte) (ruimte - maat) / 2 else p.coerceIn(ruimte - maat, 0f)
        return Offset(as1(plek.x, ruimteBreed.toFloat(), breed * z), as1(plek.y, ruimteHoog.toFloat(), hoog * z))
    }
    val dichtheid = LocalDensity.current
    Box(
        Modifier.fillMaxSize()
            .pointerInput(blad, ruimteBreed, ruimteHoog) { detectTapGestures { onKies(null) } }
            .pointerInput(blad, ruimteBreed, ruimteHoog) {
                detectTransformGestures { midden, pan, maal, _ ->
                    val nieuw = (zoom * maal).coerceIn(1f, 6f)
                    schuif = binnen(midden - (midden - schuif) * (nieuw / zoom) + pan, nieuw)
                    zoom = nieuw
                }
            },
    ) {
        Box(
            Modifier
                .graphicsLayer {
                    transformOrigin = TransformOrigin(0f, 0f)
                    scaleX = zoom
                    scaleY = zoom
                    translationX = schuif.x
                    translationY = schuif.y
                }
                .size(with(dichtheid) { breed.toDp() }, with(dichtheid) { hoog.toDp() }),
        ) {
            Image(beeld.asImageBitmap(), "Page ${blad + 1}", contentScale = ContentScale.FillBounds, modifier = Modifier.fillMaxSize())
            for (stuk in stukken) androidx.compose.runtime.key(stuk.id) { StukVlak(stuk, breed, hoog, zoom, stuk.id == gekozen, { onKies(stuk.id) }, { onVak(stuk.id, it) }) { onWeg(stuk.id) } }
        }
    }
}

@Composable
private fun StukVlak(stuk: Stuk, breed: Float, hoog: Float, zoom: Float, gekozen: Boolean, onKies: () -> Unit, onVak: (Vak) -> Unit, onWeg: () -> Unit) {
    val nu by rememberUpdatedState(stuk.vak)
    val meld by rememberUpdatedState(onVak)
    val kies by rememberUpdatedState(onKies)
    val dichtheid = LocalDensity.current
    val v = stuk.vak
    // de randen en knoppen blijven even groot, hoe ver je ook inzoomt
    fun vast(maat: Dp): Float = with(dichtheid) { maat.toPx() } / zoom
    fun alsDp(punten: Float): Dp = with(dichtheid) { punten.toDp() }
    val knop = vast(34.dp)
    val stukBreed = v.breed * breed
    val stukHoog = v.hoog * hoog
    // een datum is maar een paar millimeter hoog: eromheen mag je hem ook vastpakken
    val extraX = ((vast(56.dp) - stukBreed) / 2).coerceAtLeast(0f)
    val extraY = ((vast(44.dp) - stukHoog) / 2).coerceAtLeast(0f)
    Box(Modifier.offset { IntOffset((v.links * breed).roundToInt(), (v.boven * hoog).roundToInt()) }) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .offset { IntOffset(-extraX.roundToInt(), -extraY.roundToInt()) }
                .size(alsDp(stukBreed + 2 * extraX), alsDp(stukHoog + 2 * extraY))
                .pointerInput(breed, hoog) { detectTapGestures { kies() } }
                .pointerInput(breed, hoog) {
                    detectDragGestures(onDragStart = { kies() }) { punt, weg ->
                        punt.consume()
                        // een klein stukje mag over de rand, maar je raakt hem nooit kwijt
                        meld(nu.copy(links = (nu.links + weg.x / breed).coerceIn(-nu.breed / 2, 1 - nu.breed / 2), boven = (nu.boven + weg.y / hoog).coerceIn(-nu.hoog / 2, 1 - nu.hoog / 2)))
                    }
                },
        ) {
            Image(
                stuk.beeld.asImageBitmap(), "Added to the PDF",
                contentScale = ContentScale.FillBounds,
                modifier = Modifier.size(alsDp(stukBreed), alsDp(stukHoog)).then(if (gekozen) Modifier.border(alsDp(vast(2.dp)), LtcKleuren.accent) else Modifier),
            )
        }
        // de knoppen staan net buiten de hoeken, zodat ze niets bedekken
        if (gekozen) {
            Box(
                Modifier.offset { IntOffset((-knop * 0.95f).roundToInt(), (-knop * 0.95f).roundToInt()) }.size(alsDp(knop)).background(LtcKleuren.vlak0, CircleShape).clip(CircleShape).clickable(onClick = onWeg),
                contentAlignment = Alignment.Center,
            ) { Icon(painterResource(Deel.drawable.ic_sluiten), "Remove", tint = Color.White, modifier = Modifier.size(alsDp(knop * 0.6f))) }
            Box(
                Modifier
                    .offset { IntOffset((stukBreed - knop * 0.05f).roundToInt(), (stukHoog - knop * 0.05f).roundToInt()) }
                    .size(alsDp(knop))
                    .background(LtcKleuren.accent, CircleShape)
                    .semantics { contentDescription = "Resize" }
                    .pointerInput(breed, hoog) {
                        detectDragGestures { punt, weg ->
                            punt.consume()
                            val nieuw = (nu.breed + weg.x / breed).coerceIn(0.03f, 1.2f)
                            meld(nu.copy(breed = nieuw, hoog = nu.hoog * nieuw / nu.breed))
                        }
                    },
                contentAlignment = Alignment.Center,
            ) { Icon(painterResource(Deel.drawable.ic_vullen), null, tint = LtcKleuren.vlak0, modifier = Modifier.size(alsDp(knop * 0.6f))) }
        }
    }
}
