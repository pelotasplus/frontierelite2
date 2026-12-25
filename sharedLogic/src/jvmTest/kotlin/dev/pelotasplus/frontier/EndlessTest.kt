package dev.pelotasplus.frontier

import dev.pelotasplus.frontier.data.Bytes
import dev.pelotasplus.frontier.data.GameFiles
import dev.pelotasplus.frontier.draw.Colours
import dev.pelotasplus.frontier.draw.model.ModelTable
import dev.pelotasplus.frontier.draw.model.Models
import dev.pelotasplus.frontier.draw.model.Shape
import dev.pelotasplus.frontier.draw.model.Shapes
import dev.pelotasplus.frontier.draw.model.Sight
import dev.pelotasplus.frontier.draw.model.Stand
import dev.pelotasplus.frontier.draw.paint.DrawList
import dev.pelotasplus.frontier.draw.paint.Item
import dev.pelotasplus.frontier.draw.paint.Tree
import dev.pelotasplus.frontier.numbers.Dice
import dev.pelotasplus.frontier.texts.Names
import dev.pelotasplus.frontier.texts.Texts
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.seconds
import kotlin.time.measureTime
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/** What hung or crashed the original must end here, and quickly. */
class EndlessTest {
    private fun quickly(work: () -> Unit) = measureTime(work).let { assertTrue(it < 1.seconds, "$it") }

    /** A head of 15 words, points of four bytes, normals of four, and a program. */
    private fun model(points: List<IntArray>, normals: List<IntArray>, vararg words: Int): Shape {
        val size = 30
        val out = ArrayList<Int>()
        fun word(v: Int) { out += v and 0xFF; out += v shr 8 and 0xFF }
        val atNormals = size + 4 * points.size
        val program = atNormals + 4 * normals.size
        for (v in listOf(program, size, points.size shl 6, if (normals.isEmpty()) 0 else atNormals, 4 + 4 * normals.size, 9, 0, 0x100, 0x1C, 0x666, 0x18, 0x4500, 0x4000, 0, 0)) word(v)
        for (p in points) { out += p[1]; out += p[0]; out += p[3]; out += p[2] }
        for (n in normals) { out += n[1]; out += n[0]; out += n[3]; out += n[2] }
        for (w in words) word(w)
        return Shape.read(Bytes(ByteArray(out.size) { out[it].toByte() }), 0, ModelTable.GAME, 0)
    }

    private val upright = intArrayOf(0x7FFF, 0, 0, 0, 0x7FFF, 0, 0, 0, 0x7FFF)
    private val sight = Sight(upright, intArrayOf(0, 0, -0x7FFF), IntArray(8) { it })

    private fun put(shape: Shape, z: Long, models: Models = Passes.models, stack: Int = 0xF000) = DrawList(stack = stack).also {
        models.put(it, Colours(), shape, Stand(0, 0, z, Bytes(ByteArray(286))) { upright }, sight, Dice(), 0, intArrayOf(0, 1, 0))
    }

    /** Any model with a head of full length and room for three words of program. */
    private val itself = 0x66

    private fun items(tree: Tree): List<Item> = ArrayList<Item>().also { all -> tree.eachFarToNear { all += it } }

    /** The outlines of replays/crash3, crash4 and crash6 cross one row more often than the original has room for. */
    @Test fun moreCrossingsThanTheOriginalHadRoomFor() {
        val case = Reference.stream("program").first { it.text("table") == "made" }
        for ((low, high) in listOf(73 to 74, 72 to 73, 71 to 72)) {
            val way = if (low < high) 1 else -1
            val points = List(13) { intArrayOf(1, way * (-100 + 200 * it / 12), if (it % 2 == 0) low else high, 0) }
            val shape = model(points, emptyList(), 5, 0, 2 shl 9, 2, *IntArray(11) { (3 shl 9) or 2 * (it + 2) }, 0, 0)
            val made = Case(JsonObject(case.json + ("made" to JsonPrimitive(shape.image.data.toHexString()))))
            quickly {
                val ours = Passes.drawn(made)
                assertTrue(!ours.pixels.contentEquals(case.bytes("empty")), "$low")
            }
        }
    }

    /** Points between points are as near as the nearer end, but have a place on the screen: so a surface can be behind the view with some corners in it. */
    @Test fun aSurfaceWithEveryCornerBehindTheView() {
        val points = arrayListOf(intArrayOf(1, 20, 0, 100), intArrayOf(1, 0, 0, -100), intArrayOf(1, 90, 20, 60))
        // From the place of the point behind, half the way to a point in front again and again.
        for (front in listOf(0, 4)) {
            var last = 2
            repeat(11) {
                points += intArrayOf(13, 0, last, front)
                last = 2 * (points.size - 1)
            }
        }
        val a = 2 * 13
        val b = 2 * 24
        val sides = listOf(intArrayOf(2, 0, 0, 127), intArrayOf(2, 0, 0, -127))
        fun both(one: Int, two: Int) = intArrayOf(3 or (0x100 shl 4), one, two or 2, 3 or (0x100 shl 4), one, two or 4)
        val hidden = both((a shl 8) or b, (b + 1) shl 8)
        val seen = both((0 shl 8) or 4, 5 shl 8)
        quickly {
            assertEquals(1, items(put(model(points, sides, *seen, 0), 0).root).size)
            assertEquals(0, items(put(model(points, sides, *hidden, 0), 0).root).size)
        }
    }

    @Test fun aModelInsideItself() {
        val program = GameFiles.open(Original.files)
        val shape = Shapes(program)[ModelTable.GAME, itself]
        val data = program["seg_42aa"].data
        listOf(0x0E or (itself shl 4), 0, 0).forEachIndexed { i, word ->
            data[shape.address + shape.head.program + 2 * i] = word.toByte()
            data[shape.address + shape.head.program + 2 * i + 1] = (word shr 8).toByte()
        }
        val shapes = Shapes(program)
        quickly {
            val list = put(shapes[ModelTable.GAME, itself], 0x40000, Models(program, shapes, Passes.numbers, Texts(program, Names(program))))
            assertTrue(list.stopped)
            assertEquals(0, items(list.root).size)
        }
    }

    @Test fun aStepThatIsNotThere() {
        val points = listOf(intArrayOf(1, 20, 0, 0))
        val line = intArrayOf(2 or (0x122 shl 4), 1)
        assertEquals(1, items(put(model(points, emptyList(), *line, 0x17, 0, 0, *line, 0), 0x40000).root).size)
        assertEquals(2, items(put(model(points, emptyList(), *line, *line, 0), 0x40000).root).size)
        // A point, a normal and a model that are not there.
        for (wrong in listOf(intArrayOf(2 or (0x122 shl 4), 0x40), intArrayOf(3, 1, 0x40), intArrayOf(0x0E or (0x1FE shl 4), 0)))
            assertEquals(1, items(put(model(points, emptyList(), *line, *wrong, *line, 0), 0x40000).root).size)
    }
}
