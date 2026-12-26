package dev.pelotasplus.frontier

import dev.pelotasplus.frontier.audio.Silent
import dev.pelotasplus.frontier.draw.Framebuffer
import dev.pelotasplus.frontier.game.MainLoop
import dev.pelotasplus.frontier.game.Rules
import dev.pelotasplus.frontier.game.Screens
import dev.pelotasplus.frontier.rules.Question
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
 * A recorded flight that our rules fly alone from its first state on, or a scene of a career with the [screens] that it opens. From the
 * recording come only what the timer, the keys and, unless [draws] does it, the drawing put in. [pressed] gives another key for one of them.
 */
class Flown(private val course: Course, private val draws: Boolean = false, private val pressed: State.(Int) -> Int = { it },
            private val sounds: Heard? = null, screens: (Rules) -> Screens = { NoScreens }) {
    /** What our picture did otherwise than the recorded one. */
    val otherwise = ArrayList<String>()
    private val colours get() = state.world.colours

    val state = State.of(Original.program)
    val rules = Rules(state, Recorded.scenery, sounds = sounds ?: Silent)
    private val instruments = Instruments(state)
    private val on = Framebuffer()
    private val loop = MainLoop(rules, screens(rules))
    private val theirs = State.of(Original.program)
    private val scratch = course.ranges("scratch")
    private val timer = course.ranges("timer")
    private val words = course.ranges("words")
    private val picture = course.ranges("picture")
    private val seen = course.ranges("seen")
    /** The recordings were made without a sound card, where no tune ever plays. */
    private val silent = if (sounds == null) emptyList() else listOf(TUNE)

    init {
        state.load(course.start)
        rules.jumps.leftovers = course.list
        course.asked?.let { (page, line, word) -> state.law.question = Question(page, line, word) }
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
        val found = Performer.differences(state.snapshot(), next, scratch + timer + words + silent + open)
        return if (sounds == null) found else found.filterNot(::isTheEngineHeard)
    }

    /** Bit 7 of DS:2056 tells that the engine is heard; the recordings of the state have none. */
    private fun isTheEngineHeard(said: String): Boolean {
        if (!said.startsWith("DS:2056: ")) return false
        val (ours, theirs) = said.substringAfter(": ").split(", not ").map { it.toInt(16) }
        return ours xor theirs == 0x80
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

    private fun move(moved: ByteArray, open: List<IntRange>): List<String> {
        val before = state.snapshot()
        val heard = sounds?.calls?.size
        loop.move()
        theirs.load(moved)
        val found = differences(moved, open)
        if (found.isEmpty()) return found
        // The timer or a key came in the middle: now it is there from the beginning.
        heard?.let { while (sounds.calls.size > it) sounds.calls.removeLast() }
        state.load(before)
        take(timer)
        loop.move()
        return differences(moved, open)
    }

    private fun tick(next: ByteArray) {
        theirs.load(next)
        // An arrival clears the step after it was used; the clock still tells it.
        state.time.gathered = theirs.world.step.let { if (it != 0) it else theirs.world.clock - state.world.clock }
        state.time.plainGathered = theirs.time.plainStep
        loop.tick()
    }

    /** One pass; what is not the same, and at which of its three moments. */
    private fun one(pass: Passed): String? {
        move(pass.moved, pass.left[0]).let { if (it.isNotEmpty()) return "moved: $it" }
        sounds?.mark()
        take(words)
        take(timer)
        val key = theirs.world.data[KEY].toInt() and 0xFF
        theirs.load(pass.drawn)
        val isOver = loop.react(state.pressed(key), draw = { scene ->
            if (draws) {
                take(listOf(CAMERA))
                colours.free()
                Recorded.scenery.views.build(state.world, state = scene)
                instruments.panel.pass(on)
            }
        })
        sounds?.mark()
        if (draws) compare(pass)
        drawn()
        differences(pass.drawn, pass.left[1]).let { if (it.isNotEmpty()) return "drawn, key ${key.toString(16)}: $it" }
        take(words)
        loop.slow()
        loop.forgetPlaces()
        if (draws) {
            colours.settle()
            instruments.over.draw(on)
        }
        if (loop.after() || isOver) return "the game ended"
        rules.ourShip.showSpeed()
        tick(pass.next)
        sounds?.mark()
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
        course.end?.let { end ->
            last(end)?.let { throw AssertionError("${course.name}, the last pass, ${it.take(1200)}") }
            sounds?.mark()
            n++
        }
        return n
    }

    /** The pass in which the game ends: what was seen of it, then what it has left. */
    private fun last(all: List<ByteArray>): String? {
        val end = all.last()
        val seen = all.dropLast(1)
        if (seen.isEmpty()) loop.move() else move(seen[0], course.leftAtTheEnd).let { if (it.isNotEmpty()) return "moved: $it" }
        theirs.load(seen.firstOrNull() ?: end)
        take(timer)
        val key = theirs.world.data[KEY].toInt() and 0xFF
        var isOver = loop.react(state.pressed(key))
        if (!isOver) {
            theirs.load(seen.getOrNull(1) ?: end)
            drawn()
            loop.slow()
            loop.forgetPlaces()
            isOver = loop.after()
        }
        if (!isOver) {
            tick(end)
            isOver = loop.end != null
        }
        return if (isOver) differences(end, picture + course.leftAtTheEnd + listOf(PRISON)).takeIf { it.isNotEmpty() }?.let { "the end: $it" } else "the game goes on"
    }

    private companion object {
        val DICE = 0x1FD9..0x1FE0
        val CAMERA = 0x209F..0x20A6
        val LIGHTS = 0x1FE1..0x2004
        /** What the picture of the prison takes. */
        val PRISON = 0x596..0x5AD
        val TUNE = 0x53A3..0x53A4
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
     * The view and the cockpit drawn by us leave the same dice, light and marks, and the same places among the stars.
     */
    @Test fun theDrawingThrowsTheSameDice() {
        val names = (1..15).map { "fly$it" } + (1..6).map { "jump$it" }
        val otherwise = names.flatMap { name -> Reference.courses(name).flatMap { course -> Flown(course, draws = true).also { it.fly() }.otherwise } }
        assertTrue(otherwise.isEmpty(), "${otherwise.size}\n" + otherwise.take(8).joinToString("\n") { it.take(300) })
    }
}
