package nl.ltc.handtekening

/** Iets op een bladzijde, gemeten in delen van de bladzijde zoals je hem ziet: links en boven vanaf de hoek linksboven. */
data class Vak(val links: Float, val boven: Float, val breed: Float, val hoog: Float)

/** De zes getallen waarmee een pdf een plaatje neerzet. */
data class Plaatsing(val a: Float, val b: Float, val c: Float, val d: Float, val e: Float, val f: Float)

/**
 * Rekent een vak op het scherm om naar de pdf. Een pdf telt van linksonder, en een gedraaide bladzijde (bijna elke scan)
 * staat van binnen nog in de oude stand; zonder dit komt de handtekening dan op zijn kant of op de verkeerde plek.
 * [x] [y] [breed] [hoog]: het zichtbare deel van de bladzijde, zoals het in de pdf staat.
 */
fun plaats(vak: Vak, x: Float, y: Float, breed: Float, hoog: Float, draaiing: Int): Plaatsing {
    val draai = ((draaiing % 360) + 360) % 360
    val gekanteld = draai == 90 || draai == 270
    val zichtBreed = if (gekanteld) hoog else breed
    val zichtHoog = if (gekanteld) breed else hoog
    fun punt(px: Float, py: Float): Pair<Float, Float> = when (draai) {
        90 -> x + py to y + px
        180 -> x + breed - px to y + py
        270 -> x + breed - py to y + hoog - px
        else -> x + px to y + hoog - py
    }
    val links = vak.links * zichtBreed
    val onder = (vak.boven + vak.hoog) * zichtHoog
    val begin = punt(links, onder)
    val rechts = punt(links + vak.breed * zichtBreed, onder)
    val omhoog = punt(links, vak.boven * zichtHoog)
    return Plaatsing(rechts.first - begin.first, rechts.second - begin.second, omhoog.first - begin.first, omhoog.second - begin.second, begin.first, begin.second)
}

/** "contract.pdf" wordt "contract (signed).pdf", en niet "(signed) (signed)". Versie 1 schreef nog "(getekend)". */
fun getekendeNaam(naam: String): String = naam.removeSuffix(".pdf").removeSuffix(".PDF").removeSuffix(" (signed)").removeSuffix(" (getekend)").ifBlank { "document" } + " (signed).pdf"
