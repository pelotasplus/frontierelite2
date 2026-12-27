package dev.pelotasplus.frontier

import dev.pelotasplus.frontier.draw.model.Globe
import dev.pelotasplus.frontier.draw.model.Air
import dev.pelotasplus.frontier.draw.paint.*
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.sqrt
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** What things were made from, over all recordings. */
class FormsTest {
    /** A place on the screen as the original rounds it: the row counts from below. What is nearer than 100h it takes to be there. */
    private fun seen(p: LongArray, n: Int): Pair<Int, Int>? {
        if (p[3 * n + 2] < 0x40L shl Form.FINER) return null
        val z = maxOf(p[3 * n + 2], 0x100L shl Form.FINER)
        return floor(160 + 256.0 * p[3 * n] / z).toInt() to 84 - floor(256.0 * p[3 * n + 1] / z).toInt()
    }

    private fun isNear(p: LongArray, n: Int, x: Int, y: Int): Boolean {
        if (x !in 0..<320 || y !in 0..<168) return true
        val (ours, down) = seen(p, n) ?: return true
        return abs(ours - x) <= 1 && abs(down - y) <= 1
    }

    /** Why the form does not belong to the item, or null. */
    private fun wrong(item: Item, counts: HashMap<String, Int>): String? {
        val form = item.form
        if (item is Item.Label || item is Item.Group || item is Item.Branch) return if (form == null) null else "it has a form"
        if (form == null) return "it has none"
        val kind = "${item::class.simpleName} ${form::class.simpleName}"
        counts[kind] = (counts[kind] ?: 0) + 1
        fun corners(at: IntArray, order: IntArray): String? {
            val p = (form as Corners).places
            if (p.size != 3 * order.size) return "${p.size / 3} corners, not ${order.size}"
            for ((i, n) in order.withIndex()) if (!isNear(p, i, at[2 * n], at[2 * n + 1])) return "corner $i of ${p.map { it / 4096.0 }} at ${seen(p, i)}, not ${at.toList()}"
            return null
        }
        fun middle(p: LongArray, x: Int, y: Int, size: Int?, across: Int, depth: Int): String? {
            if (!isNear(p, 0, x + 1, y + 1)) return "its middle is at ${seen(p, 0)}, not $x, $y"
            val ours = 256.0 * across / depth
            // A made-up case so wide that the original's number has no room for it.
            if (ours > 0x7FFF) return null
            return if (size != null && abs(ours - size) > 1.1 + size / 256) "it is $ours wide, not $size" else null
        }
        return when (item) {
            is Item.Triangle -> corners(item.corners, intArrayOf(0, 1, 2))
            is Item.Quad -> corners(item.corners, intArrayOf(0, 1, 3, 2))
            is Item.Textured -> corners(item.corners, IntArray(item.corners.size / 2) { it })
            is Item.Curve -> corners(item.points, intArrayOf(0, 1, 2, 3))
            is Item.Line -> {
                val p = (form as Corners).places
                if (p.size != 6) "${p.size / 3} ends" else ends(p, item)
            }
            is Item.Disc -> (form as Round).let {
                if (it.light != null) "a light" else if (it.isNear) near(it, item.x, item.y, item.size) else middle(it.middle, item.x, item.y, item.size, it.across, it.depth)
            }
            is Item.Dot -> (form as Round).let { middle(it.middle, item.x, item.y, null, it.across, it.depth) }
            is Item.Beacon -> (form as Round).let { middle(it.middle, item.x + 1, item.y + 1, null, it.across, it.depth) }
            is Item.Discs -> (form as Rounds).let { f ->
                if (f.middles.size / 3 != item.places.size / 2) "${f.middles.size / 3} discs" else
                    (0..<item.places.size / 2).firstOrNull { !isNear(f.middles, it, item.places[2 * it] + 1, item.places[2 * it + 1] + 1) }?.let { "disc $it" }
            }
            is Item.Banded -> if (form is Globe) null else "$form"
            is Item.Outlined -> when (form) {
                is Corners -> if (form.places.size in setOf(9, 12)) null else "${form.places.size / 3} corners"
                is Outline3D -> form.parts.firstOrNull { it.places.size != 3 * intArrayOf(2, 4, 1)[it.kind] || (it.kind == Part.CIRCLE) != (it.direction != null) }?.let { "a part of ${it.places.size}" }
                is Tube, is Spike, is Air -> null
                is Round -> if (form.light != null || form.isNear) null else "no light"
                else -> "$form"
            }
        }
    }

    /** So near that a ball looks wider than it is, and not round its middle. */
    private fun near(form: Round, x: Int, y: Int, size: Int): String? {
        val (cx, cy, cz) = List(3) { form.middle[it] / 4096.0 }
        val r = form.across / 2.0
        val clear = cz * cz - r * r
        val wide = 512 * r * sqrt(clear + cx * cx + cy * cy) / clear
        val atX = 160 + 256 * cx * cz / clear
        val atY = 84 - 256 * cy * cz / clear
        val play = 2 + size / 64
        return if (abs(wide - size) <= play && abs(atX - x - 1) <= play && abs(atY - y - 1) <= play) null else "$wide wide at $atX, $atY, not $size at $x, $y"
    }

    /** Each end of the line on the screen lies on the line in space. */
    private fun ends(p: LongArray, item: Item.Line): String? {
        val (ax, ay) = seen(p, 0) ?: return null
        val (bx, by) = seen(p, 1) ?: return null
        val wide = maxOf(abs(bx - ax), abs(by - ay))
        for ((x, y) in listOf(item.x1 to item.y1, item.x2 to item.y2)) {
            // Twice the area over the longer side: how far beside the line it is.
            val away = if (wide == 0) maxOf(abs(x - ax), abs(y - ay)).toDouble() else abs((bx - ax).toDouble() * (y - ay) - (by - ay).toDouble() * (x - ax)) / wide
            if (away > 2) return "$x, $y is $away beside $ax, $ay to $bx, $by"
        }
        return null
    }

    private fun check(set: String) {
        val counts = HashMap<String, Int>()
        val wrong = ArrayList<String>()
        var things = 0
        var lists = 0
        for (one in Lists.of(set)) {
            lists++
            for (item in Lists.items(one.list.root)) {
                things++
                wrong(item, counts)?.let { wrong += "${one.name}, $item: $it" }
            }
        }
        println("$set: $counts")
        assertTrue(wrong.isEmpty(), "$set: ${wrong.size} of $things forms\n" + wrong.take(8).joinToString("\n"))
        assertEquals(Lists.sets[set], lists, set)
    }

    @Test fun everyThingHasOne() = Lists.sets.keys.forEach(::check)

    /** Neither the pixels nor the colours, the dice or the length of the list know of them. */
    @Test fun nothingElseChanges() {
        for (set in Lists.sets.keys) for ((plain, own) in Lists.of(set, hasForms = false).zip(Lists.of(set))) {
            val name = "$set, ${plain.name}"
            assertTrue(plain.after.contentEquals(own.after), name)
            assertTrue(plain.colours.state().contentEquals(own.colours.state()), "$name: colours")
            assertEquals(listOf(plain.dice, plain.list.top, plain.list.stopped, plain.list.air), listOf(own.dice, own.list.top, own.list.stopped, own.list.air), name)
            assertTrue(Lists.items(plain.list.root).all { it.form == null }, name)
        }
    }
}
