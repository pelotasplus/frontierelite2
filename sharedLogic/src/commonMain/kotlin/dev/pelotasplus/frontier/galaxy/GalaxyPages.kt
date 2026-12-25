package dev.pelotasplus.frontier.galaxy

import dev.pelotasplus.frontier.texts.Argument
import dev.pelotasplus.frontier.texts.Texts
import dev.pelotasplus.frontier.texts.Values

/** A text with its codes, and where it stands on the screen. */
class PlacedText(val x: Int, val y: Int, val bytes: ByteArray)

/** What the star map writes about a system. */
class GalaxyPages(private val galaxy: Galaxy, private val texts: Texts) {
    /** el2m02:306a; [majorBodies] is what StarSystem.majorBodies says. */
    fun overview(f: Facts, majorBodies: Int): List<PlacedText> {
        if (f.population == 0) return listOf(PlacedText(10, 0x5F, texts.wrap(texts.expand(0x84B3), WIDE)))
        return listOf(
            PlacedText(10, 0x5F, texts.expand(0x84A0, Values(a = s8(majorBodies)))),
            PlacedText(10, 0x73, texts.wrap(texts.expand(f.story), WIDE)),
        )
    }

    /** What is bought and sold, and what is forbidden (el2m02:32ef). */
    fun trade(f: Facts): List<PlacedText> {
        val out = arrayListOf(PlacedText(2, 0x3B, texts.expand(0x84B4)))
        val down = HashMap<Int, Int>()
        for ((item, code) in galaxy.knownFor(f.number).goods.withIndex()) {
            val much = code and 7
            val x = when {
                code and 0x80 != 0 -> 0x100
                much < 3 -> continue
                code and 8 != 0 -> if (much < 5) 0xC1 else 0x80
                else -> if (much < 5) 0x41 else 2
            }
            val y = down[x] ?: 0x45
            down[x] = y + 9
            out.add(PlacedText(x, y, texts.expand(0x8E00 + item)))
        }
        return out
    }

    /** el2m02:33b4. */
    fun government(f: Facts): List<PlacedText> {
        val known = galaxy.knownFor(f.number)
        val square = f.number.square
        val people = Values(0x84C9 + known.government, 0x84BA + known.government, 0x84B7 + known.allegiance, Argument(0x84D8 + known.people))
        val sector = Values(square.x - SOL_SQUARE.x, square.y - SOL_SQUARE.y, f.number.n)
        return listOf(PlacedText(0x28, 0x63, texts.expand(0x84B5, people)), PlacedText(0x28, 0x8B, texts.expand(0x84B6, sector)))
    }

    private companion object {
        const val WIDE = 300
    }
}
