package nl.ltc.handtekening

/** Doorzichtig plaatje met alleen de inkt. */
class Inkt(val punten: IntArray, val breed: Int, val hoog: Int)

/**
 * Haalt een handtekening uit een foto van papier. Elk punt wordt vergeleken met het papier eromheen, niet met één vaste grens:
 * zo blijft een schaduw over de foto weg. Geeft null als er geen inkt te vinden is.
 */
fun haalInktUit(foto: IntArray, breed: Int, hoog: Int, kleur: Int): Inkt? {
    val licht = FloatArray(foto.size) { val p = foto[it]; 0.3f * (p shr 16 and 255) + 0.59f * (p shr 8 and 255) + 0.11f * (p and 255) }
    // som van alles linksboven van een punt: daarmee is het gemiddelde van elk vlak vier optellingen
    val som = DoubleArray((breed + 1) * (hoog + 1))
    for (y in 0 until hoog) {
        var rij = 0.0
        for (x in 0 until breed) {
            rij += licht[y * breed + x]
            som[(y + 1) * (breed + 1) + x + 1] = som[y * (breed + 1) + x + 1] + rij
        }
    }
    val straal = (maxOf(breed, hoog) / 14).coerceAtLeast(8)
    val dekking = IntArray(foto.size)
    for (y in 0 until hoog) for (x in 0 until breed) {
        val x0 = (x - straal).coerceAtLeast(0); val x1 = (x + straal + 1).coerceAtMost(breed)
        val y0 = (y - straal).coerceAtLeast(0); val y1 = (y + straal + 1).coerceAtMost(hoog)
        val papier = ((som[y1 * (breed + 1) + x1] - som[y0 * (breed + 1) + x1] - som[y1 * (breed + 1) + x0] + som[y0 * (breed + 1) + x0]) / ((x1 - x0) * (y1 - y0))).toFloat()
        val donkerder = 1 - licht[y * breed + x] / papier.coerceAtLeast(1f)
        dekking[y * breed + x] = (((donkerder - 0.14f) / 0.2f).coerceIn(0f, 1f) * 255).toInt()
    }
    // losse stipjes tellen niet mee voor de rand
    val inRij = IntArray(hoog); val inKolom = IntArray(breed)
    for (y in 0 until hoog) for (x in 0 until breed) if (dekking[y * breed + x] > 128) { inRij[y]++; inKolom[x]++ }
    val boven = inRij.indexOfFirst { it > 2 }; val onder = inRij.indexOfLast { it > 2 }
    val links = inKolom.indexOfFirst { it > 2 }; val rechts = inKolom.indexOfLast { it > 2 }
    if (boven < 0 || links < 0 || onder - boven < 8 || rechts - links < 8) return null
    val rand = 6
    val l = (links - rand).coerceAtLeast(0); val r = (rechts + rand).coerceAtMost(breed - 1)
    val b = (boven - rand).coerceAtLeast(0); val o = (onder + rand).coerceAtMost(hoog - 1)
    val nb = r - l + 1; val nh = o - b + 1
    return Inkt(IntArray(nb * nh) { i -> dekking[(b + i / nb) * breed + l + i % nb] shl 24 or (kleur and 0xFFFFFF) }, nb, nh)
}
