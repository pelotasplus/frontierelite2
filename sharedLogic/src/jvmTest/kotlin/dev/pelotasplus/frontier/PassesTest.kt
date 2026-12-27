package dev.pelotasplus.frontier

import dev.pelotasplus.frontier.data.Bytes
import dev.pelotasplus.frontier.draw.Colours
import dev.pelotasplus.frontier.draw.Palette
import dev.pelotasplus.frontier.draw.model.ModelTable
import dev.pelotasplus.frontier.draw.model.Shape
import dev.pelotasplus.frontier.draw.model.Sight
import dev.pelotasplus.frontier.draw.model.Stand
import dev.pelotasplus.frontier.draw.model.Watch
import dev.pelotasplus.frontier.draw.paint.Canvas
import dev.pelotasplus.frontier.draw.paint.DrawList
import dev.pelotasplus.frontier.draw.view.Scenery
import dev.pelotasplus.frontier.galaxy.FrameLeftovers
import dev.pelotasplus.frontier.galaxy.Leftovers
import dev.pelotasplus.frontier.numbers.Dice
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Draws the recorded passes of the original again. */
object Passes {
    val scenery by lazy { Scenery(Original.program) }
    val shapes get() = scenery.shapes
    val art get() = scenery.art
    val font get() = scenery.font
    val numbers get() = scenery.numbers
    val models get() = scenery.models
    val painter get() = scenery.painter

    class Drawn(val pixels: ByteArray, val colours: Colours, val dice: Dice, val list: DrawList? = null)

    fun frame(case: Case) = FrameLeftovers(case.ints("values"), case.ints("second"), case.int("mirrored"),
        if (case.has("eye")) case.ints("eye") else null, if (case.has("scale")) case.int("scale") else 0, if (case.has("light")) case.ints("light") else null)

    private fun shape(case: Case): Shape {
        val table = case.text("table")
        if (table == "made") return Shape.read(Bytes(case.bytes("made")), 0, ModelTable.GAME, 0)
        return shapes[ModelTable.valueOf(table.uppercase()), case.int("model")]
    }

    /** The same with forms, and [before] is told what the canvas held. */
    fun drawn(set: String, case: Case, hasForms: Boolean, before: (ByteArray) -> Unit): Drawn {
        this.hasForms = hasForms
        this.before = before
        return try { if (set == "star-maps") map(case) else drawn(case) } finally {
            this.hasForms = false
            this.before = {}
        }
    }

    private var hasForms = false
    private var before: (ByteArray) -> Unit = {}

    fun drawn(case: Case, watch: Watch? = null): Drawn {
        val stand = case.longs("place").let { Stand(it[0], it[1], it[2], Bytes(case.bytes("record"))) { IntArray(9) { i -> Bytes(case.bytes("record")).s16(2 * i) } } }
        val outer = FrameLeftovers(case.ints("left"), case.ints("second"), case.int("mirrored"))
        val inner = if (case.has("inner")) case.cases("inner").map(::frame) else null
        val left = Leftovers(frames = if (inner == null) listOf(outer).iterator() else (listOf(outer) + inner).iterator())
        return painted(case) { list, colours, dice ->
            list.stack = case.int("stack")
            models.put(list, colours, shape(case), stand, Sight(case.ints("camera"), case.ints("light"), case.ints("shades")), dice, case.int("day"), case.ints("detail"), left, watch)
        }
    }

    fun map(case: Case): Drawn = painted(case) { list, colours, dice ->
        for (call in case.cases("calls")) {
            val record = Bytes(call.bytes("record"))
            val own = if (call.text("own_points").toBoolean()) List(record.u16(0x7A)) { Shape.point(record, 0xFA + 4 * it) } else null
            list.stack = call.int("stack")
            models.putReady(list, colours, shapes[ModelTable.valueOf(call.text("table").uppercase()), record.u16(0x5A)], record,
                Sight(IntArray(9), call.ints("light"), call.ints("shades")), dice, case.int("day"), case.ints("detail"), points = own)
        }
    }

    private fun painted(case: Case, put: (DrawList, Colours, Dice) -> Unit): Drawn {
        val colours = Colours().also { it.load(case.bytes("colours")) }
        val (a, b) = case.ints("dice")
        val dice = Dice(a, b)
        val list = DrawList(top = case.int("top")).also { it.hasForms = hasForms }
        put(list, colours, dice)
        val canvas = Canvas(art, case.bytes("empty"))
        case.ints("edges").copyInto(canvas.edges)
        colours.settle()
        before(canvas.pixels.copyOf())
        painter.paint(list, colours, canvas)
        list.air?.let { colours.air = it }
        return Drawn(canvas.pixels, colours, dice, list)
    }

    /** What differs from the recording, in words, or null. */
    fun wrong(case: Case, ours: Drawn, dice: Boolean = true): String? {
        difference(case.bytes("pixels"), ours.pixels)?.let { return it }
        val palette = case.bytes("palette")
        val made = ours.colours.palette(palette)
        for (n in ours.colours.given() + 0x7F) if (made.of(n) != Palette(palette).of(n)) return "colour ${n.toString(16)} is ${made.of(n)}, not ${Palette(palette).of(n)}"
        val stand = listOf(ours.dice.a, ours.dice.b)
        return if (dice && case.ints("dice_after").toList() != stand) "the dice stand at $stand" else null
    }

    private fun Palette.of(n: Int) = rgb.copyOfRange(3 * n, 3 * n + 3).toList()

    /** The models that differ, the first of each with its place. */
    fun check(set: String, air: Int, draw: (Case) -> Drawn = ::drawn): Int {
        var all = 0
        val wrong = ArrayList<String>()
        for (case in Reference.stream(set)) {
            all++
            val said = try {
                wrong(case, draw(case).also { if (it.list?.air == null) it.colours.air = air })
            } catch (e: Exception) {
                e.stackTraceToString().lines().take(4).joinToString(" ")
            } ?: continue
            wrong += "${case.name}${if (case.has("model")) " ${case.text("table")} ${case.int("model").toString(16)}" else ""}: $said"
        }
        assertTrue(wrong.isEmpty(), "$set: ${wrong.size} of $all differ\n" + wrong.take(5).joinToString("\n"))
        return all
    }

    /** What the palette of the original has behind everything, in space and on the maps. */
    const val SPACE = 0x030317
    const val MAP = 0x030313
}

class PassesTest {
    @Test fun everyRig() = assertEquals(8, Passes.check("rig", Passes.SPACE))
    @Test fun everyFirst() = assertEquals(41, Passes.check("first", Passes.SPACE))
    @Test fun everyPointsPass() = assertEquals(40, Passes.check("points", Passes.SPACE))
    @Test fun everyProgram() = assertEquals(231, Passes.check("program", Passes.SPACE))
    @Test fun everyScene() = assertEquals(1420, Passes.check("scenes", Passes.SPACE))
    @Test fun everyBand() = assertEquals(20, Passes.check("bands", Passes.SPACE))
    @Test fun everyBall() = assertEquals(767, Passes.check("planets", Passes.SPACE))
    @Test fun everyMap() = assertEquals(52, Passes.check("star-maps", Passes.MAP, Passes::map))

    @Test fun everyBeacon() {
        assertEquals(119, Passes.check("beacons", Passes.SPACE))
        val sizes = Reference.stream("beacons").flatMap { it.ints("sizes").toList() }.groupingBy { it }.eachCount()
        assertTrue(sizes.size > 10 && sizes.values.all { it >= 4 }, "$sizes")
    }
}
