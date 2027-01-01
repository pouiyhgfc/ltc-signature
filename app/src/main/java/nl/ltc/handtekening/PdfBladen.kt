package nl.ltc.handtekening

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import java.io.Closeable
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

class Bladzijde(val beeld: Bitmap, val punten: Float)

/** De bladzijden van een pdf als plaatjes. Android staat maar één open bladzijde tegelijk toe. */
class PdfBladen(context: Context, pdf: Uri) : Closeable {
    private val bestand = context.contentResolver.openFileDescriptor(pdf, "r") ?: throw java.io.FileNotFoundException()
    private val lezer = try {
        PdfRenderer(bestand)
    } catch (e: Exception) {
        bestand.close()
        throw e
    }
    private val slot = Mutex()
    private var dicht = false
    val aantal: Int = lezer.pageCount

    suspend fun lees(blad: Int, breed: Int): Bladzijde? = withContext(Dispatchers.IO) {
        slot.withLock {
            if (dicht) return@withLock null
            lezer.openPage(blad).use { p ->
                val beeld = Bitmap.createBitmap(breed, (breed.toLong() * p.height / p.width).toInt().coerceIn(1, 6000), Bitmap.Config.ARGB_8888)
                beeld.eraseColor(Color.WHITE)
                p.render(beeld, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                Bladzijde(beeld, p.width.toFloat())
            }
        }
    }

    override fun close() {
        // op de achtergrond, want een bladzijde die nog getekend wordt moet eerst klaar zijn
        CoroutineScope(Dispatchers.IO).launch { slot.withLock { dicht = true; lezer.close() } }
    }
}
