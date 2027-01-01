package nl.ltc.handtekening

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class HandtekeningTest {
    private val vak = Vak(0.1f, 0.2f, 0.5f, 0.1f)

    @Test fun `gewone bladzijde`() = assertEquals(Plaatsing(100f, 0f, 0f, 40f, 30f, 290f), plaats(vak, 10f, 10f, 200f, 400f, 0))

    /** Gedraaide bladzijden: het midden van de pdf blijft het midden, en rechts van het plaatje wijst de kant op die je ziet. */
    @Test fun `gedraaide bladzijden`() {
        val midden = Vak(0.4f, 0.45f, 0.2f, 0.1f)
        for (draai in listOf(0, 90, 180, 270, -90, 450)) {
            val p = plaats(midden, 10f, 20f, 200f, 400f, draai)
            assertEquals(110f, p.e + p.a / 2 + p.c / 2, 0.01f)
            assertEquals(220f, p.f + p.b / 2 + p.d / 2, 0.01f)
        }
        assertTrue(plaats(midden, 0f, 0f, 200f, 400f, 90).b > 0)
        assertTrue(plaats(midden, 0f, 0f, 200f, 400f, 180).a < 0)
        assertTrue(plaats(midden, 0f, 0f, 200f, 400f, 270).b < 0)
    }

    @Test fun namen() {
        assertEquals("contract (signed).pdf", getekendeNaam("contract.pdf"))
        assertEquals("contract (signed).pdf", getekendeNaam("contract (getekend).pdf"))
        assertEquals("document (signed).pdf", getekendeNaam(""))
    }

    @Test fun `inkt uit een foto met schaduw`() {
        val b = 600; val h = 400
        // papier loopt van licht naar donker, met een dikke golf inkt erop
        val foto = IntArray(b * h) { i ->
            val x = i % b; val y = i / b
            val papier = 235 - x * 110 / b
            val inkt = x in 150..450 && kotlin.math.abs(y - 200 - 40 * kotlin.math.sin(x / 30.0)) < 4
            val g = if (inkt) papier / 3 else papier
            0xFF shl 24 or (g shl 16) or (g shl 8) or g
        }
        val inkt = haalInktUit(foto, b, h, 0xFF111111.toInt())
        assertNotNull(inkt)
        assertEquals(312f, inkt!!.breed.toFloat(), 8f)
        assertEquals(100f, inkt.hoog.toFloat(), 12f)
        // de hoeken zijn papier en dus doorzichtig, ook aan de donkere kant
        assertEquals(0, inkt.punten[inkt.breed - 1] ushr 24)
        assertTrue(inkt.punten.any { it ushr 24 == 255 })
        assertNull(haalInktUit(IntArray(b * h) { 0xFFEEEEEE.toInt() }, b, h, 0))
    }
}
