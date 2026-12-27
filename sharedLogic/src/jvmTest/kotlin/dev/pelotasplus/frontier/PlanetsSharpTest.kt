package dev.pelotasplus.frontier

import dev.pelotasplus.frontier.draw.Colours
import dev.pelotasplus.frontier.draw.model.BallData
import dev.pelotasplus.frontier.draw.model.Globe
import dev.pelotasplus.frontier.draw.paint.DrawList
import dev.pelotasplus.frontier.draw.paint.Item
import dev.pelotasplus.frontier.draw.paint.Path
import dev.pelotasplus.frontier.draw.sharp.Outer
import dev.pelotasplus.frontier.draw.sharp.SharpPainter
import dev.pelotasplus.frontier.draw.sharp.Shore
import dev.pelotasplus.frontier.draw.sharp.Vec
import dev.pelotasplus.frontier.draw.sharp.real
import dev.pelotasplus.frontier.numbers.Numbers
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.sqrt
import kotlin.test.Test
import kotlin.test.assertTrue

/** The planets of the sharp picture against those of the original. */
class PlanetsSharpTest {
    private val numbers = Numbers(Original.program)

    private fun planets(vararg sets: String) = sets.asSequence().flatMap { set ->
        Lists.of(set).flatMap { one -> Lists.items(one.list.root).filterIsInstance<Item.Banded>().map { Planet("$set/${one.name}", it, it.form as Globe, one.colours) } }
    }

    private data class Planet(val name: String, val item: Item.Banded, val globe: Globe, val colours: Colours)

    /** The curves of its outline, which have the colour 0. */
    private fun outline(path: Path): List<List<Int>> = ArrayList<List<Int>>().also { out ->
        var i = 0
        while (i < path.size) {
            val kind = path.parts[i]
            if (kind == Path.CURVE && path.parts[i + 1] == 0) out += List(8) { k -> path.parts[i + 2 + k] }
            i += if (kind == Path.LINE) 6 else if (kind == Path.CURVE) 10 else 3
        }
    }

    @Test fun theHorizonIsTheOriginals() {
        var n = 0
        val far = ArrayList<Pair<Double, String>>()
        for ((name, item, globe) in planets("views", "planets", "bands", "opening", "scenes")) {
            n++
            val ours = Outer(numbers, globe.limb).curves
            val theirs = outline(item.path)
            if (ours.size != theirs.size) {
                far += 999.0 to name
                continue
            }
            for ((a, b) in ours zip theirs) {
                // Ours is where the lines of the curve are, half a point to the left and above the whole numbers it is made from.
                val away = (0..7).maxOf { abs(a[it] + 0.5 - b[it]) }
                far += away to "$name ${a.map { it.toInt() }} $b"
            }
        }
        far.sortByDescending { it.first }
        println("$n planets, at most ${far.take(5)}")
        assertTrue(n > 800 && far[0].first <= 2.5, "${far[0]}")
    }

    private val painter = SharpPainter(Original.program, Passes.art, Passes.font)

    /** How high the eye is, in radii. */
    private fun Globe.high() = middle.sumOf { it.toDouble() * it }.let { sqrt(it) } / limb.radius.real - 1

    /** The corners of all that is painted for a planet alone, in points. */
    private fun corners(item: Item.Banded, colours: Colours, rows: Int): List<Pair<Float, Float>> {
        val list = DrawList().also { it.put(1, 0, Item.Banded(item.path).also { own ->
            own.form = item.form
            own.entries = IntArray(item.entries.size) { n -> 16 + n }
        }) }
        val mesh = painter.paint(list, colours, rows)
        return List(mesh.count) { mesh.places[2 * it] to mesh.places[2 * it + 1] }.distinct()
    }

    /** Whether this point shows the ball itself, not only the larger one of the caps, which reaches over its horizon. */
    private fun Globe.isBefore(x: Int, y: Int): Boolean {
        val way = Vec((x + 0.5 - 159.5) / 256, (84.5 - y - 0.5) / 256, 1.0).unit()
        val to = Vec(middle[0].toDouble(), middle[1].toDouble(), middle[2].toDouble())
        return (way.dot(to) * way.dot(to) - to.dot(to)) / (limb.radius.real * limb.radius.real) + 1 > 0.02
    }

    /** Where the coasts of the original bend, in the view and away from its edges. */
    private fun bends(path: Path, globe: Globe) = buildSet {
        var i = 0
        while (i < path.size) {
            val kind = path.parts[i]
            if (kind == Path.LINE && path.parts[i + 1] != 0) for (k in intArrayOf(2, 4)) (path.parts[i + k] to path.parts[i + k + 1]).let { (x, y) -> if (x in 3..316 && y in 3..164 && globe.isBefore(x, y)) add(x to y) }
            i += if (kind == Path.LINE) 6 else if (kind == Path.CURVE) 10 else 3
        }
    }

    /** What the original calls inside is to the right of every coast, as [dev.pelotasplus.frontier.draw.sharp.Globes] takes it. */
    @Test fun coastsGoRoundTheLand() {
        var hints = 0
        val seen = HashSet<BallData.Land>()
        for ((name, _, globe) in planets("views", "planets", "opening", "scenes")) for (land in globe.ball.borders) {
            if (land !is BallData.Land || !seen.add(land)) continue
            for (hint in land.hints) {
                hints++
                assertTrue(Shore(land.points.map { unit(it) }).isRight(unit(hint)), "$name ${hint.toList()}")
            }
        }
        assertTrue(hints >= 3, "$hints")
    }

    private fun unit(p: IntArray) = Vec(p[0].toByte().toDouble(), p[1].toByte().toDouble(), p[2].toByte().toDouble()).unit()

    @Test fun coastsBendWhereTheOriginalsDo() {
        var bends = 0
        val far = ArrayList<Triple<Double, Int, String>>()
        for ((name, item, globe, colours) in planets("views", "planets", "opening", "scenes")) {
            if (globe.high() < 1 / 64.0 || globe.ball.borders.isEmpty()) continue
            val theirs = bends(item.path, globe)
            if (theirs.isEmpty()) continue
            val ours = corners(item, colours, 1200)
            val away = theirs.map { (x, y) -> ours.minOf { hypot(it.first - x - 0.5, it.second - y - 0.5) } }
            bends += away.size
            far += Triple(away.max(), away.count { it > 1.5 }, name)
        }
        far.sortByDescending { it.second }
        println("${far.size} planets, $bends bends, ${far.sumOf { it.second }} more than 1.5 away: ${far.take(12)}")
        // Where two borders lie on each other we have no corners, and at the rim of a ball a point is a long way.
        assertTrue(bends > 10_000 && far.sumOf { it.second } < bends / 200, "${far[0]}")
    }

    @Test fun aFinerWindowHasMoreOfTheSameCoast() {
        var n = 0
        for ((name, item, globe, colours) in planets("views")) {
            if (globe.ball.borders.none { it is BallData.Land } || bends(item.path, globe).size < 20) continue
            n++
            val coarse = corners(item, colours, 200)
            val fine = corners(item, colours, 1200)
            assertTrue(fine.size > coarse.size, "$name ${coarse.size} ${fine.size}")
        }
        println("$n coasts")
        assertTrue(n > 0)
    }
}
