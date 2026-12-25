package dev.pelotasplus.frontier

import dev.pelotasplus.frontier.draw.model.Projection
import dev.pelotasplus.frontier.draw.model.Watch
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class FrameTest {
    @Test fun everyProjection() {
        val projection = Projection(Original.program)
        for (case in Reference.stream("project")) {
            val p = case.ints("in")
            projection.of(p[0], p[1], p[2])
            assertEquals(case.ints("out").toList(), listOf(projection.x and 0xFFFF, projection.y and 0xFFFF), p.toList().toString())
        }
    }

    /** What a trace of the original saw of its points must be among ours; the lights as often as there. */
    private class Seen : Watch {
        val seen = HashSet<List<Int>>()
        val middle = HashSet<List<Int>>()
        val placed = HashSet<List<Int>>()
        val lit = ArrayList<Int>()

        override fun shown(x: Int, y: Int, camera: IntArray) { seen += listOf(x, y) + camera.toList() }
        override fun between(x: Int, y: Int, depth: Int) { middle += listOf(x, y, depth) }
        override fun placed(camera: IntArray, turned: IntArray) { placed += camera.toList() + turned.toList() }
        override fun lit(light: Int) { lit += light }
    }

    @Test fun everyPoint() {
        var points = 0
        for (case in Reference.stream("points")) {
            val ours = Seen()
            Passes.drawn(case, ours)
            val theirs = Case(case.json.getValue("points").obj)
            for ((kind, made) in listOf("seen" to ours.seen, "middle" to ours.middle, "placed" to ours.placed)) for (row in theirs.list(kind)) {
                points++
                assertTrue(row.numbers().toList() in made, "${case.name}: $kind ${row.numbers().toList()} is not made")
            }
            assertEquals(theirs.ints("lit").sorted(), ours.lit.sorted(), case.name)
        }
        assertTrue(points > 1000, "$points points")
    }
}
