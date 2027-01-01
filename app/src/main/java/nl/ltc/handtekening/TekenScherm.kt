package nl.ltc.handtekening

import android.content.Context
import android.content.pm.ActivityInfo
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.ImageDecoder
import android.graphics.Paint
import android.net.Uri
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import kotlin.math.hypot
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import nl.ltc.deel.HoofdKnop
import nl.ltc.deel.Knop
import nl.ltc.deel.LtcKleuren
import nl.ltc.deel.StilleKnop
import nl.ltc.deel.meld
import nl.ltc.deel.R as Deel

const val ZWART = 0xFF111111.toInt()
const val BLAUW = 0xFF1B3A9E.toInt()

/** Een stukje lijn met zijn eigen dikte. */
data class Lijntje(val van: Offset, val naar: Offset, val dikte: Float)

/** Snel getekend is dunner, zoals met een echte pen; de dikte verandert geleidelijk. */
fun dikte(vorige: Float, afstand: Float, ms: Long, basis: Float): Float {
    val snelheid = afstand / basis / ms.coerceAtLeast(1)
    val doel = basis * (1.25f - (snelheid * 0.9f).coerceAtMost(0.75f))
    return vorige + (doel - vorige) * 0.3f
}

@Composable
fun TekenScherm(onTerug: () -> Unit, onKlaar: (Bitmap) -> Unit) {
    val context = LocalContext.current
    val activity = LocalActivity.current
    val werk = rememberCoroutineScope()
    val halen = remember { mutableStateListOf<List<Lijntje>>() }
    var nu by remember { mutableStateOf<List<Lijntje>>(emptyList()) }
    var kleur by remember { mutableStateOf(ZWART) }
    val basis = with(LocalDensity.current) { 3.6.dp.toPx() }
    val foto = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) werk.launch {
            val beeld = withContext(Dispatchers.Default) { context.uitFoto(uri, kleur) }
            if (beeld != null) onKlaar(beeld) else context.meld("No signature found. Take a photo of just your signature, on white paper and in good light.")
        }
    }
    // liggend is er ruimte voor een hele handtekening
    DisposableEffect(Unit) {
        activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        onDispose { activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED }
    }
    Column(Modifier.fillMaxSize().background(LtcKleuren.vlak0).clickable(enabled = false) {}.displayCutoutPadding().navigationBarsPadding().padding(horizontal = 12.dp, vertical = 8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(bottom = 8.dp)) {
            Knop(Deel.drawable.ic_terug, "Back", onTerug)
            KleurKnop(ZWART, "Black ink", kleur) { kleur = it }
            KleurKnop(BLAUW, "Blue ink", kleur) { kleur = it }
            Spacer(Modifier.weight(1f))
            StilleKnop("Use photo", { foto.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) })
            StilleKnop("Start over", { halen.clear() }, aan = halen.isNotEmpty())
            HoofdKnop("Save", { onKlaar(alsBeeld(halen.flatten(), kleur)) }, aan = halen.isNotEmpty())
        }
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.fillMaxSize().clip(RoundedCornerShape(18.dp)).background(Color(0xFFFAFAF8)).pointerInput(basis) {
                awaitEachGesture {
                    val begin = awaitFirstDown()
                    begin.consume()
                    var vorige = begin.position
                    var tijd = begin.uptimeMillis
                    var d = basis
                    // een tik is een punt, zoals op een i
                    val lijn = ArrayList<Lijntje>().apply { add(Lijntje(vorige, vorige, basis * 1.2f)) }
                    nu = lijn.toList()
                    while (true) {
                        val punt = awaitPointerEvent().changes.firstOrNull { it.id == begin.id } ?: break
                        // ook de punten tussen twee beelden in: anders wordt een snelle krul hoekig
                        for (stap in punt.historical.map { it.position to it.uptimeMillis } + (punt.position to punt.uptimeMillis)) {
                            val afstand = hypot(stap.first.x - vorige.x, stap.first.y - vorige.y)
                            if (afstand < 1.5f) continue
                            d = dikte(d, afstand, stap.second - tijd, basis)
                            lijn.add(Lijntje(vorige, stap.first, d))
                            vorige = stap.first
                            tijd = stap.second
                        }
                        punt.consume()
                        nu = lijn.toList()
                        if (!punt.pressed) break
                    }
                    halen.add(lijn.toList())
                    nu = emptyList()
                }
            }.semantics { contentDescription = "Drawing area" },
        ) {
            Canvas(Modifier.fillMaxSize()) {
                val y = size.height * 0.74f
                drawLine(Color(0xFFD5D5D0), Offset(size.width * 0.08f, y), Offset(size.width * 0.92f, y), 1.5.dp.toPx())
                for (lijn in halen + listOf(nu)) for (l in lijn) drawLine(Color(kleur), l.van, l.naar, l.dikte, StrokeCap.Round)
            }
            if (halen.isEmpty() && nu.isEmpty()) Text("Sign here", style = MaterialTheme.typography.titleLarge, color = Color(0xFFB9B9B4))
        }
    }
}

@Composable
private fun KleurKnop(kleur: Int, naam: String, gekozen: Int, onKies: (Int) -> Unit) {
    Box(
        Modifier.size(40.dp).clip(CircleShape).clickable { onKies(kleur) }.semantics { contentDescription = naam }
            .border(2.5.dp, if (kleur == gekozen) LtcKleuren.accent else LtcKleuren.lijn, CircleShape).padding(6.dp).background(if (kleur == ZWART) Color(0xFF3A3A3D) else Color(kleur), CircleShape),
    )
}

/** Precies om de lijnen heen geknipt, en groot genoeg om scherp af te drukken. */
private fun alsBeeld(lijnen: List<Lijntje>, kleur: Int): Bitmap {
    val rand = lijnen.maxOf { it.dikte }
    val links = lijnen.minOf { minOf(it.van.x, it.naar.x) } - rand
    val boven = lijnen.minOf { minOf(it.van.y, it.naar.y) } - rand
    val breed = lijnen.maxOf { maxOf(it.van.x, it.naar.x) } + rand - links
    val hoog = lijnen.maxOf { maxOf(it.van.y, it.naar.y) } + rand - boven
    val schaal = (1400f / breed).coerceAtMost(1000f / hoog).coerceIn(0.2f, 3f)
    return Bitmap.createBitmap((breed * schaal).toInt().coerceAtLeast(1), (hoog * schaal).toInt().coerceAtLeast(1), Bitmap.Config.ARGB_8888).also { beeld ->
        val doek = Canvas(beeld).apply { scale(schaal, schaal); translate(-links, -boven) }
        val verf = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = kleur; strokeCap = Paint.Cap.ROUND; style = Paint.Style.STROKE }
        for (l in lijnen) {
            verf.strokeWidth = l.dikte
            // een lijn zonder lengte tekent Android niet
            doek.drawLine(l.van.x, l.van.y, l.naar.x + if (l.van == l.naar) 0.1f else 0f, l.naar.y, verf)
        }
    }
}

private fun Context.uitFoto(uri: Uri, kleur: Int): Bitmap? = runCatching {
    val beeld = ImageDecoder.decodeBitmap(ImageDecoder.createSource(contentResolver, uri)) { decoder, info, _ ->
        decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
        val deel = 1600f / maxOf(info.size.width, info.size.height)
        if (deel < 1) decoder.setTargetSize((info.size.width * deel).toInt(), (info.size.height * deel).toInt())
    }.copy(Bitmap.Config.ARGB_8888, false)
    val punten = IntArray(beeld.width * beeld.height).also { beeld.getPixels(it, 0, beeld.width, 0, 0, beeld.width, beeld.height) }
    haalInktUit(punten, beeld.width, beeld.height, kleur)?.let { Bitmap.createBitmap(it.punten, it.breed, it.hoog, Bitmap.Config.ARGB_8888) }
}.getOrNull()
