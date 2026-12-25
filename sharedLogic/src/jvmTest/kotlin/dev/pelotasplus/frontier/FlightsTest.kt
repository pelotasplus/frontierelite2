package dev.pelotasplus.frontier

import dev.pelotasplus.frontier.draw.Colours
import dev.pelotasplus.frontier.game.MainLoop
import dev.pelotasplus.frontier.game.Rules
import dev.pelotasplus.frontier.game.Screens
import dev.pelotasplus.frontier.rules.State
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Nothing but the view is ever open. */
object NoScreens : Screens {
    override fun opens(key: Int) = false
    override fun key(key: Int) = false
}

/**
 * A recorded flight that our rules fly alone from its first state on. From the recording come only what the timer, the keys and,
 * unless [draws] does it, the drawing put in.
 */
class Flown(private val course: Course, private val draws: Boolean = false) {
    /** What our picture did otherwise than the recorded one. */
    val otherwise = ArrayList<String>()
    private val colours get() = state.world.colours

    val state = State.of(Original.program)
    val rules = Rules(state, Recorded.scenery)
    private val loop = MainLoop(rules, NoScreens)
    private val theirs = State.of(Original.program)
    private val scratch = course.ranges("scratch")
    private val timer = course.ranges("timer")
    private val words = course.ranges("words")
    private val picture = course.ranges("picture")
    private val seen = course.ranges("seen")

    init {
        state.load(course.start)
        rules.jumps.leftovers = course.list
    }

    private fun take(places: List<IntRange>) {
        for (place in places) theirs.world.data.copyInto(state.world.data, place.first, place.first, place.last + 1)
    }

    private fun takeSeen(places: List<IntRange>) {
        for ((a, b) in state.things.zip(theirs.things)) for (place in places) b.bytes.copyInto(a.bytes, place.first, place.first, place.last + 1)
    }

    /** What drawing clears once it has shown it: the marks of a beam, of a hit shield and of a flash. */
    private fun takeMarks() {
        for ((a, b) in state.things.zip(theirs.things).drop(1)) a.put8(0x11D, a.u8(0x11D) and (b.u8(0x11D) or 0xE0))
    }

    private fun differences(next: ByteArray, open: List<IntRange>): List<String> {
        rules.messages.put()
        return Performer.differences(state.snapshot(), next, scratch + timer + words + open)
    }

    private fun drawn() {
        take(picture + listOf(DICE))
        takeSeen(seen)
        takeMarks()
        val flags = state.world.data[FLAGS].toInt() and 0xFD or (theirs.world.data[FLAGS].toInt() and 2)
        state.world.data[FLAGS] = flags.toByte()
    }

    /** What our picture left: the dice, the light, and what each thing knows of its place in it. */
    private fun compare(pass: Passed) {
        val ours = state.snapshot()
        val places = listOf(DICE, LIGHTS)
        val found = Performer.differences(ours, pass.drawn, emptyList()).filter { said ->
            val at = said.substringBefore(':')
            if (at.startsWith("DS:")) places.any { at.substring(3).toInt(16) in it } else at.startsWith("thing") && at.substringAfter("+ ").dropLast(1).toInt(16).let { b -> b == 0x11D || seen.any { b in it } }
        }
        if (found.isNotEmpty()) otherwise += "${course.name}, pass $passes (state ${state.world.state.toString(16)}, look ${state.world.look}): $found"
    }

    private var passes = 0

    /** One pass; what is not the same, and at which of its three moments. */
    private fun one(pass: Passed): String? {
        val before = state.snapshot()
        loop.move()
        theirs.load(pass.moved)
        var found = differences(pass.moved, pass.left[0])
        if (found.isNotEmpty()) {
            // The timer or a key came in the middle: now it is there from the beginning.
            state.load(before)
            take(timer)
            loop.move()
            found = differences(pass.moved, pass.left[0])
        }
        if (found.isNotEmpty()) return "moved: $found"
        take(words)
        take(timer)
        val key = theirs.world.data[KEY].toInt() and 0xFF
        theirs.load(pass.drawn)
        val isOver = loop.react(key, draw = { scene ->
            if (draws) {
                take(listOf(CAMERA))
                colours.free()
                Recorded.scenery.views.build(state.world, state = scene)
            }
        })
        if (draws) compare(pass)
        drawn()
        differences(pass.drawn, pass.left[1]).let { if (it.isNotEmpty()) return "drawn: $it" }
        take(words)
        loop.slow()
        if (loop.after() || isOver) return "the game ended"
        rules.ourShip.showSpeed()
        theirs.load(pass.next)
        // An arrival clears the step after it was used; the clock still tells it.
        state.time.gathered = theirs.world.step.let { if (it != 0) it else theirs.world.clock - state.world.clock }
        state.time.plainGathered = theirs.time.plainStep
        loop.tick()
        takeSeen(seen.take(1))
        takeMarks()
        differences(pass.next, pass.left[2] + picture).let { if (it.isNotEmpty()) return "next: $it" }
        take(words + timer + picture)
        return null
    }

    /** How many passes were flown. */
    fun fly(): Int {
        var n = 0
        for (pass in course.passes) {
            one(pass)?.let { throw AssertionError("${course.name}, pass $n, ${it.take(1200)}") }
            n++
            passes = n
        }
        return n
    }

    private companion object {
        val DICE = 0x1FD9..0x1FE0
        val CAMERA = 0x209F..0x20A6
        val LIGHTS = 0x1FE1..0x2004
        const val FLAGS = 0x200B
        const val KEY = 0x8908
    }
}

class FlightsTest {
    private fun all(names: List<String>, courses: Int, passes: Int) {
        val wrong = ArrayList<String>()
        var flown = 0
        var many = 0
        for (name in names) for (course in Reference.courses(name)) {
            many++
            try {
                flown += Flown(course).fly()
            } catch (e: AssertionError) {
                wrong += e.message.orEmpty()
            } catch (e: IllegalStateException) {
                wrong += "$name: ${e.stackTraceToString().take(700)}"
            }
        }
        assertTrue(wrong.isEmpty(), "${wrong.size} of $many\n" + wrong.joinToString("\n"))
        assertEquals(courses, many)
        assertEquals(passes, flown)
    }

    @Test fun everyFlight() = all((1..15).map { "fly$it" }, 15, 1310)

    @Test fun everyJumpFlown() = all((1..6).map { "jump$it" }, 16, 396)

    /**
     * The view drawn by us leaves the same dice, light and marks. Only the places among the stars that the cockpit asks for,
     * the ship's and its target's, are not there yet.
     */
    @Test fun theDrawingThrowsTheSameDice() {
        val names = (1..15).map { "fly$it" } + (1..6).map { "jump$it" }
        val otherwise = names.flatMap { name -> Reference.courses(name).flatMap { course -> Flown(course, draws = true).also { it.fly() }.otherwise } }
        val wrong = otherwise.filter { said -> PLACE.replace(said.substringAfter("["), "").isNotBlank() }
        assertTrue(wrong.isEmpty(), "${wrong.size}\n" + wrong.take(8).joinToString("\n") { it.take(300) })
        assertEquals(61, otherwise.size)
    }

    private companion object {
        val PLACE = Regex("""thing \w+h \+ (1[3-9a-f]|2[0-9ab])h: \w+, not \w+(, |])""")
    }
}
