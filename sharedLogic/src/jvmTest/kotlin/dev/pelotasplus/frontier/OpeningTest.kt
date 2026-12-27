package dev.pelotasplus.frontier

import dev.pelotasplus.frontier.draw.Framebuffer
import dev.pelotasplus.frontier.draw.paint.Canvas
import dev.pelotasplus.frontier.draw.view.Gravestone
import dev.pelotasplus.frontier.draw.view.Opening
import dev.pelotasplus.frontier.draw.view.World
import dev.pelotasplus.frontier.galaxy.Leftovers
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** The opening and the end, against 202 pictures of the original. */
class OpeningTest {
    private val opening = Opening(Original.program, Recorded.scenery)

    private fun check(set: String, draw: (Case, World, Canvas, Framebuffer, Leftovers) -> Unit): Int {
        var all = 0
        val wrong = ArrayList<String>()
        for (case in Reference.stream(set)) {
            all++
            val world = Recorded.world(case)
            val canvas = Canvas(Passes.art)
            case.ints("edges").copyInto(canvas.edges)
            val on = Framebuffer()
            draw(case, world, canvas, on, Leftovers(frames = case.cases("frames").map(Passes::frame).iterator()))
            Passes.wrong(case, Passes.Drawn(on.pixels, world.colours, world.dice), dice = false)?.let { wrong += "${case.name}: $it" }
        }
        assertTrue(wrong.isEmpty(), "$set: ${wrong.size} of $all differ\n" + wrong.take(8).joinToString("\n"))
        return all
    }

    private fun opened(set: String) = check(set) { case, world, canvas, on, left ->
        world.titled = case.int("titled") != 0
        opening.paint(world, canvas, on, left)
    }

    @Test fun everyOpeningPicture() {
        assertEquals(152, opened("opening"))
        assertEquals(29, opened("opening-live"))
    }

    /** The app has none of the old memory. In the first picture of scene 4 a wall of the ship above is missing, else a few points differ. */
    @Test fun theOpeningWithoutLeftovers() {
        val wrong = (Reference.stream("opening") + Reference.stream("opening-live")).toList().mapNotNull { case ->
            val world = Recorded.world(case).also { it.titled = case.int("titled") != 0 }
            val on = Framebuffer()
            opening.paint(world, Canvas(Passes.art).also { case.ints("edges").copyInto(it.edges) }, on)
            val theirs = case.bytes("pixels")
            theirs.indices.count { theirs[it] != on.pixels[it] }.takeIf { it > 0 }?.let { case.name to it }
        }
        assertEquals(listOf("scene4-first" to 14800, "scene4-early" to 13, "scene4-any" to 6, "scene19-late" to 190, "scene19-last" to 74), wrong)
    }

    @Test fun theScenesOfTheExport() {
        val theirs = Original.export("opening").list("scenes").map { it.obj }
        assertEquals(23, theirs.size)
        for ((ours, it) in opening.scenes.zip(theirs)) {
            assertEquals(listOf(it.int("number"), it.int("start"), it.int("end"), it.int("first"), it.int("model")),
                listOf(ours.number, ours.start, ours.end, ours.first, ours.model))
            assertEquals(it.text("divisor"), ours.divisor.toString())
        }
        assertEquals(23, opening.scenes.size)
    }

    /** Past the last scene the clock and the words start anew. */
    @Test fun afterTheLastSceneTheFirst() {
        val world = Recorded.world(Reference.stream("opening").first()).also { it.titled = true }
        world.clock = opening.scenes.last().end
        opening.paint(world, Canvas(Passes.art), Framebuffer())
        assertEquals(0x400, world.clock)
        assertEquals(false, world.titled)
        world.clock = 0x15CB40
        opening.paint(world, Canvas(Passes.art), Framebuffer())
        assertEquals(true, world.titled)
    }

    @Test fun everyGravestone() {
        val stone = Gravestone(Recorded.scenery)
        val count = check("ending") { case, world, canvas, on, left ->
            val (kind, frame) = case.name.split('-')
            val passed = 0x3D090 - FAR.getValue(kind) + 1988 * frame.toInt()
            stone.paint(world, case.bytes("commander"), passed, canvas, on, left)
        }
        assertEquals(21, count)
    }

    /** It comes nearer for 19 seconds, stands still before that, and is over. */
    @Test fun theStoneIsOver() {
        val stone = Gravestone(Recorded.scenery)
        assertEquals(false, stone.over(0))
        assertEquals(false, stone.over(0xE7EEF))
        assertEquals(true, stone.over(0xE7EF0))
    }

    @Test fun aNameOfAnyLengthFitsTheStone() {
        val stone = Gravestone(Recorded.scenery)
        for (name in listOf("", "A", "W".repeat(8), "W".repeat(200))) {
            val world = Recorded.world(Reference.stream("ending").first())
            stone.paint(world, name.encodeToByteArray(), 0x30000, Canvas(Passes.art), Framebuffer())
        }
    }

    internal companion object {
        /** How far away the name was when the recording began; each pass takes 1,988 from it. */
        val FAR = mapOf("meant" to 0x3D090, "short" to 0x20000, "long" to 0x20000, "near" to 0x88B9, "nearest" to 0x88B8, "nearer" to 0x88B7,
            "past" to 1, "behind" to -5, "last" to -0xAAE5F)
    }
}
