package dev.pelotasplus.frontier.galaxy

import dev.pelotasplus.frontier.numbers.Num
import dev.pelotasplus.frontier.numbers.Numbers
import dev.pelotasplus.frontier.texts.Font
import dev.pelotasplus.frontier.texts.Texts
import dev.pelotasplus.frontier.texts.Values

/** What the star map writes about one body (el2m02:310b). */
class SystemPages(private val texts: Texts, private val numbers: Numbers, private val font: Font) {
    fun body(system: StarSystem, index: Int): List<PlacedText> {
        val bodies = system.bodies
        val b = bodies[index]
        val out = ArrayList<PlacedText>()
        if (b.type in 1..0x3F) {
            val whole = numbers.wholeUnsigned(Num(b.mass.mantissa, b.mass.exponent - 0x3F))
            val mass = (whole.toUInt().toLong() * EARTHS shr 18).toInt()
            out.add(PlacedText(10, 0x69, texts.expand(0x84A1, Values(b.temperature - 273, mass))))
            val ports = bodies.drop(index + 1).takeWhile { it.type == Body.SETTLEMENT }.map { it.name }
            val said = if (ports.isEmpty()) texts.expand(0x84A7) else ports.reduce { all, name -> all + COMMA + name }
            out.add(PlacedText(0x52, 0x7D, said))
        }
        if (b.period.mantissa != 0) out += orbit(bodies, index)
        var x = 10
        val y = if (b.type and 0xFF in 1..0x3F) 0x5F else 0x7D
        for (text in listOf(b.name, ":  ".encodeToByteArray(), texts.expand(0x8476 + b.type / 2))) {
            out.add(PlacedText(x, y, text))
            x += text.sumOf { font.step(it.toInt() and 0xFF) }
        }
        return out
    }

    private fun orbit(bodies: List<Body>, index: Int): List<PlacedText> {
        val b = bodies[index]
        val (text, unit) = when {
            b.period.exponent > 0x1B -> 0x84A6 to YEARS
            b.period.exponent > 0x13 -> 0x84A5 to DAYS
            else -> 0x84A4 to HOURS
        }
        val period = Values(b = numbers.wholeUnsigned(numbers.mul(unit, b.period)))
        var axis = numbers.whole(numbers.mul(SUNS, b.axis))
        // Two stars go around the point between them, each at half the distance that is told.
        val pair = bodies.getOrNull(b.parent - 1)?.type == 0 && index - b.parent + 1 <= 2
        if (pair) axis *= 2
        val way = Values(axis, b.eccentricity, 3600 * b.tilt shr 16)
        return listOf(PlacedText(0x52, 0x87, texts.expand(text, period)), PlacedText(10, 0x87, texts.expand(if (pair) 0x84A3 else 0x84A2, way)))
    }

    private companion object {
        const val EARTHS = 0xAB5A
        val YEARS = Num(0x551F, -21)
        val DAYS = Num(0x6117, -16)
        val HOURS = Num(0x48D1, -11)
        val SUNS = Num(0x759A, -37)
        val COMMA = byteArrayOf(0x2C)
    }
}
