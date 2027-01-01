package nl.ltc.handtekening

import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore.Downloads
import com.tom_roush.harmony.awt.geom.AffineTransform
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.io.MemoryUsageSetting
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.encryption.InvalidPasswordException
import com.tom_roush.pdfbox.pdmodel.graphics.image.LosslessFactory
import com.tom_roush.pdfbox.util.Matrix
import java.io.File
import nl.ltc.deel.Document

const val PDF = "application/pdf"
private val UITMAP = "${Environment.DIRECTORY_DOWNLOADS}/LTC Signed/"

// versie 1 was Nederlands; wat daar staat, blijft in de lijst
private val OUDE_MAP = "${Environment.DIRECTORY_DOWNLOADS}/LTC Getekend/"

/** De bewaarde handtekeningen: doorzichtige plaatjes, alleen in deze app. */
class Handtekeningen(context: Context) {
    private val map = File(context.filesDir, "handtekeningen").apply { mkdirs() }

    fun alle(): List<File> = map.listFiles { f -> f.name.endsWith(".png") }.orEmpty().sortedByDescending { it.name }

    fun bewaar(beeld: Bitmap): File = File(map, "${System.currentTimeMillis()}.png").apply { outputStream().use { beeld.compress(Bitmap.CompressFormat.PNG, 100, it) } }

    fun gooiWeg(wat: File) { wat.delete() }

    fun zetTerug(wat: File, inhoud: ByteArray) = wat.writeBytes(inhoud)
}

fun leesBeeld(bestand: File): Bitmap? = BitmapFactory.decodeFile(bestand.path)

/** Tekst als plaatje: dan klopt elke letter, ook Arabisch of Chinees, en ziet het er in de pdf net zo uit als op het scherm. */
fun tekstBeeld(tekst: String): Bitmap {
    val verf = Paint(Paint.ANTI_ALIAS_FLAG).apply { textSize = TEKST_MAAT; typeface = Typeface.SANS_SERIF; color = 0xFF111111.toInt() }
    val maat = verf.fontMetricsInt
    return Bitmap.createBitmap((verf.measureText(tekst) + 8).toInt().coerceIn(8, 4000), maat.descent - maat.ascent, Bitmap.Config.ARGB_8888).also {
        Canvas(it).drawText(tekst, 4f, -maat.ascent.toFloat(), verf)
    }
}

const val TEKST_MAAT = 72f

/** Iets wat je op de pdf gezet hebt. */
data class Stuk(val id: Int, val blad: Int, val beeld: Bitmap, val vak: Vak)

sealed interface Uitslag {
    class Klaar(val document: Document) : Uitslag
    /** Er staat al een officiële ondertekening in; die wordt ongeldig als je iets verandert. */
    data object AlOndertekend : Uitslag
    class Mislukt(val waarom: String) : Uitslag
}

/** Zet alles op een kopie. Het origineel blijft zoals het is. */
fun Context.onderteken(pdf: Uri, naam: String, stukken: List<Stuk>, tochDoor: Boolean): Uitslag {
    PDFBoxResourceLoader.init(applicationContext)
    return try {
        val invoer = contentResolver.openInputStream(pdf) ?: return Uitslag.Mislukt("This PDF no longer exists.")
        invoer.use { PDDocument.load(it, MemoryUsageSetting.setupMixed(32L * 1024 * 1024).setTempDir(cacheDir)) }.use { document ->
            if (document.isEncrypted) {
                if (!document.currentAccessPermission.canModify()) return Uitslag.Mislukt("The author of this PDF has turned off changes. Ask for a version you're allowed to sign.")
                document.isAllSecurityToBeRemoved = true
            }
            if (!tochDoor && document.signatureDictionaries.isNotEmpty()) return Uitslag.AlOndertekend
            zetOp(document, stukken)
            Uitslag.Klaar(schrijf(document, getekendeNaam(naam)))
        }
    } catch (_: InvalidPasswordException) {
        Uitslag.Mislukt("This PDF has a password. The app can't sign it.")
    } catch (_: Exception) {
        // bij een rare pdf gooit PdfBox van alles; wat je erop gezet hebt, mag daar niet door verdwijnen
        Uitslag.Mislukt("Couldn't save. The PDF may be damaged, or the phone is full.")
    } catch (_: OutOfMemoryError) {
        Uitslag.Mislukt("This PDF is too large for your phone.")
    }
}

fun zetOp(document: PDDocument, stukken: List<Stuk>) {
    val beelden = HashMap<Bitmap, com.tom_roush.pdfbox.pdmodel.graphics.image.PDImageXObject>()
    for ((nummer, opBlad) in stukken.groupBy { it.blad }) {
        val blad = document.getPage(nummer)
        val zicht = blad.cropBox
        // resetContext: de pdf kan zelf nog verschoven of gedraaid staan waar hij ophoudt
        PDPageContentStream(document, blad, PDPageContentStream.AppendMode.APPEND, true, true).use { inhoud ->
            for (stuk in opBlad) {
                val p = plaats(stuk.vak, zicht.lowerLeftX, zicht.lowerLeftY, zicht.width, zicht.height, blad.rotation)
                val beeld = beelden.getOrPut(stuk.beeld) { LosslessFactory.createFromImage(document, stuk.beeld) }
                inhoud.drawImage(beeld, Matrix(AffineTransform(p.a, p.b, p.c, p.d, p.e, p.f)))
            }
        }
    }
}

private fun Context.schrijf(document: PDDocument, naam: String): Document {
    val waarden = ContentValues().apply {
        put(Downloads.DISPLAY_NAME, naam)
        put(Downloads.MIME_TYPE, PDF)
        put(Downloads.RELATIVE_PATH, UITMAP)
        put(Downloads.IS_PENDING, 1)
    }
    val uit = contentResolver.insert(Downloads.EXTERNAL_CONTENT_URI, waarden) ?: throw java.io.IOException("no space")
    try {
        contentResolver.openOutputStream(uit)?.use { document.save(it) } ?: throw java.io.IOException("no space")
        contentResolver.update(uit, ContentValues().apply { put(Downloads.IS_PENDING, 0) }, null, null)
    } catch (e: Throwable) { // ook bij te weinig geheugen
        contentResolver.delete(uit, null, null) // een half bestand laten we niet achter
        throw e
    }
    return getekend().firstOrNull { it.uri == uit } ?: Document(uit, naam, UITMAP, 0, System.currentTimeMillis())
}

/** Wat deze app eerder heeft opgeslagen, nieuwste eerst. */
fun Context.getekend(): List<Document> {
    val velden = arrayOf(Downloads._ID, Downloads.DISPLAY_NAME, Downloads.SIZE, Downloads.DATE_MODIFIED)
    return contentResolver.query(Downloads.EXTERNAL_CONTENT_URI, velden, "${Downloads.RELATIVE_PATH} IN (?, ?)", arrayOf(UITMAP, OUDE_MAP), "${Downloads.DATE_MODIFIED} DESC")?.use { c ->
        buildList { while (c.moveToNext()) add(Document(ContentUris.withAppendedId(Downloads.EXTERNAL_CONTENT_URI, c.getLong(0)), c.getString(1).orEmpty(), UITMAP, c.getLong(2), c.getLong(3) * 1000)) }
    }.orEmpty()
}
