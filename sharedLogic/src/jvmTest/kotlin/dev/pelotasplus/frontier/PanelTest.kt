package dev.pelotasplus.frontier

import dev.pelotasplus.frontier.draw.Colours
import dev.pelotasplus.frontier.draw.Framebuffer
import dev.pelotasplus.frontier.draw.Palettes
import dev.pelotasplus.frontier.draw.paint.Canvas
import dev.pelotasplus.frontier.draw.view.Look
import dev.pelotasplus.frontier.draw.view.World
import dev.pelotasplus.frontier.galaxy.Leftovers
import dev.pelotasplus.frontier.galaxy.SpaceObject
import dev.pelotasplus.frontier.rules.Doing
import dev.pelotasplus.frontier.rules.Said
import dev.pelotasplus.frontier.rules.State
import dev.pelotasplus.frontier.rules.ships.Reach
import dev.pelotasplus.frontier.screens.Mark
import dev.pelotasplus.frontier.screens.Over
import dev.pelotasplus.frontier.screens.Panel
import dev.pelotasplus.frontier.screens.Scanner
import dev.pelotasplus.frontier.screens.Writer
import dev.pelotasplus.frontier.texts.Argument
import dev.pelotasplus.frontier.texts.Values
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** The state of a recorded picture, with all that draws the cockpit. */
class Instruments(val state: State) {
    private val scenery = Recorded.scenery
    val write = Writer(state, scenery.art, scenery.font)
    val scanner = Scanner(state, scenery.art)
    val panel = Panel(state, write, scanner, Reach(state, scenery.galaxy))
    val over = Over(state, write)

    companion object {
        /** What a case holds: the data segment, the flags and the things. */
        fun of(case: Case): Instruments {
            val state = State.of(Original.program)
            val data = case.bytes("data")
            val pool = case.bytes("pool")
            for (thing in state.things) thing.flag = pool[thing.slot].toInt() and 0xFF
            var at = 0x74
            for (thing in state.things) {
                val size = if (thing.slot == 0) 0x60 else SpaceObject.SIZE
                pool.copyInto(thing.bytes, 0, at, at + size)
                at += size
            }
            data.copyInto(state.world.data)
            state.world.colours.load(data.copyOfRange(COLOURS, World.SIZE.coerceAtMost(data.size)))
            return Instruments(state)
        }

        private const val COLOURS = 0xA22
    }
}

class PanelTest {
    /** The whole picture before the pointer is drawn, as one pass makes it. */
    private fun painted(case: Case): Pair<Instruments, Framebuffer> {
        val ours = Instruments.of(case)
        val world = ours.state.world
        val on = Framebuffer(case.bytes("back"))
        val canvas = Canvas(Passes.art, on.pixels.copyOf(Canvas.WIDTH * Canvas.HEIGHT))
        for (n in 0..1) canvas.edges[n] = (0..3).fold(0) { sum, k -> sum or (world.data[0x57C7 + 4 * n + k].toInt() and 0xFF shl 8 * k) }
        val frames = case.cases("frames").map(Passes::frame).iterator()
        // At the end the camera goes round, which is a rule of the game.
        if (world.state == Doing.GONE) world.outsideAcross += world.step ushr 2
        val list = Recorded.views.build(world, Leftovers(frames = frames, stack = case.bytes("cut")))
        if (world.state == Doing.JUMPING && world.look > Look.REAR) {
            world.look = Look.AHEAD
            ours.panel.controls(on)
        }
        ours.panel.pass(on)
        Recorded.views.paint(world, list, canvas)
        canvas.pixels.copyInto(on.pixels)
        ours.over.draw(on)
        check(!frames.hasNext()) { "not every frame was made" }
        return ours to on
    }

    private fun wrong(case: Case, pixels: ByteArray, colours: Colours?): String? {
        difference(case.bytes("pixels"), pixels)?.let { return it }
        val theirs = case.bytes("palette")
        val made = (colours ?: Colours()).palette(Palettes(Original.program).fixed).rgb
        val seen = pixels.map { it.toInt() and 0xFF }.toSet()
        return seen.firstOrNull { n -> (colours != null || n < 0x7F) && (0..2).any { made[3 * n + it] != theirs[3 * n + it] } }?.let { "colour ${it.toString(16)}" }
    }

    private fun check(set: String, size: Int, one: (Case) -> String?) {
        val cases = Reference.stream(set, "step3").toList()
        val wrong = cases.mapNotNull { case ->
            val said = try { one(case) } catch (e: Exception) { e.stackTraceToString().lines().take(5).joinToString(" ") }
            said?.let { "${case.name}: $it" }
        }
        assertTrue(wrong.isEmpty(), "$set: ${wrong.size} of ${cases.size} differ\n" + wrong.take(8).joinToString("\n"))
        assertEquals(size, cases.size)
    }

    @Test fun everyCockpit() = check("cockpit", 219) { case -> painted(case).let { (ours, on) -> wrong(case, on.pixels, ours.state.world.colours) } }

    @Test fun everyPanel() = check("panels", 20) { case ->
        val ours = Instruments.of(case)
        val on = Framebuffer()
        ours.panel.whole(on)
        ours.panel.pass(on)
        case.bytes("pixels").copyInto(on.pixels, 0, 0, Canvas.WIDTH * Canvas.HEIGHT)
        wrong(case, on.pixels, null)
    }

    @Test fun everyMark() = check("scanner", 34) { case ->
        val ours = Instruments.of(case).scanner.marks()
        val theirs = case.list("marks").map { mark -> mark.numbers().let { (x, y, height, colour) -> Mark(x, y, height, colour) } }
        if (ours == theirs) null else "$ours, not $theirs"
    }

    @Test fun everyMessageOnThePanel() = check("messages", 15) { case ->
        val state = State.of(Original.program)
        for ((n, colour) in case.bytes("inks").withIndex()) state.panel.setInk(n, colour.toInt())
        state.world.day = case.int("day")
        val (a, b, c, e) = case.ints("values")
        val on = Framebuffer()
        val kind = case.int("kind")
        Instruments(state).panel.message(Said(case.int("text"), false, Values(a, b, c, e = Argument(e)), if (kind < 0) null else case.bytes("sender"), kind = kind), on)
        difference(case.bytes("pixels"), on.pixels)
    }
}
