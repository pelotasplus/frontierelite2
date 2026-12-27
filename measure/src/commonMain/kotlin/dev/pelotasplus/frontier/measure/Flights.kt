package dev.pelotasplus.frontier.measure

import dev.pelotasplus.frontier.audio.Silent
import dev.pelotasplus.frontier.data.Program
import dev.pelotasplus.frontier.draw.view.Scenery
import dev.pelotasplus.frontier.game.FlightScreen
import dev.pelotasplus.frontier.game.Lasting
import dev.pelotasplus.frontier.rules.Doing
import dev.pelotasplus.frontier.rules.files.SaveFolder
import dev.pelotasplus.frontier.screens.Input
import dev.pelotasplus.frontier.screens.Key
import kotlin.time.TimeSource

/** A game that is played by keys, and how long its whole passes take: the rules, the picture, the panel and the palette. */
internal abstract class Played(private val program: Program, private val scenery: Scenery, private val ear: Ear? = null) {
    protected val disk = SaveFolder()
    private val lasting = Lasting(disk)
    protected lateinit var screen: FlightScreen
        private set
    protected val state get() = screen.game.state

    private fun pass(input: Input) {
        screen.rows = Kind.rows
        screen.pass(input, TICKS)
        ear?.hear()
    }

    protected fun start(how: Int) { screen = FlightScreen(program, scenery, how, lasting, ear?.box ?: Silent) }
    protected fun go(passes: Int = 1, vararg held: Int) = repeat(passes) { pass(Input(held = held.toSet())) }
    protected fun press(vararg keys: Int) = keys.forEach { pass(Input(keys = listOf(it))) }

    protected fun until(what: String, isDone: () -> Boolean) {
        repeat(MOST) { if (isDone()) return else go() }
        error("$what never came")
    }

    protected fun timed(vararg keys: Int): Long {
        val from = TimeSource.Monotonic.markNow()
        pass(Input(keys = keys.toList()))
        return from.elapsedNow().inWholeMicroseconds
    }

    /** On the map: the first star in reach where the pointer comes to, by a round of the four ways from this one on. */
    protected fun findStar(way: Int = 0) {
        press(Key.F2)
        val here = state.here.star
        fun isFound() = state.panel.jumpChosen != 0 && state.goal.star != here && state.goal.needs in 1..0x7FFF
        var tries = 0
        while (!isFound()) {
            check(tries < 48) { "no star in reach" }
            // A round of the four ways, from the wanted one on.
            go(8, WAYS[(tries++ / 12 + way) % 4])
            go(2)
        }
    }

    protected fun report(name: String, took: LongArray) {
        took.sort()
        println("${Kind.word}pass $name median ${took[took.size / 2]} us slowest ${took.last()} us")
        Kind.saw(name, screen.shown.sharp?.mesh)
    }

    protected fun sixty(name: String) = report(name, LongArray(60) { timed() })

    protected companion object {
        const val TICKS = 2
        const val MOST = 9000
        const val ROSS = 0x001
        const val MARS = 0x101
        const val LAVE = 0x201
        const val LAUNCH = '1'.code
        const val ENGINE = 0xF7
        const val JUMP = 0xF8
        /** The arrows: left, up, right, down. */
        val WAYS = intArrayOf(0xCB, 0xC8, 0xCD, 0xD0)
    }
}

/** Flights, maps and arrivals. */
internal class Flights(program: Program, scenery: Scenery) : Played(program, scenery) {

    fun measure() {
        repeat(2) { isTold ->
            start(LAVE)
            press(Key.F4, LAUNCH)
            if (isTold == 1) sixty("hall of Lave") else go(60)
        }
        start(MARS)
        press(Key.F4, LAUNCH)
        go(20)
        press(ENGINE)
        go(40)
        sixty("over Mars")
        away()
        sixty("Sol with its traffic")
        press(Key.F2)
        sixty("map of the stars")
        press(SYSTEM)
        sixty("system map")
        press(Key.F1, Key.F2, GALAXY)
        sixty("map of the galaxy")
        press(Key.F1, Key.F2, Key.F2)
        sixty("orbits")
        for ((n, from) in listOf(ROSS to 0, LAVE to 1, LAVE to 0).withIndex()) arrival(n + 1, from.first, from.second)
    }

    /** Far enough from the ground and from the port. */
    private fun away() {
        press(WHEELS)
        go(17, FASTER, NOSE_UP)
        go(150, FASTER)
        press(TWICE)
        go(700)
        press(ONCE)
    }

    /** The pass in which another system is made, and the first pictures of it: it is there once, so it is taken as it comes. */
    private fun arrival(n: Int, from: Int, way: Int) {
        start(from)
        press(Key.F4, LAUNCH)
        if (from == ROSS) {
            go(20)
            press(ENGINE)
            go(200)
            away()
        } else until("the flight") { state.world.state == Doing.BY_HAND }
        findStar(way)
        press(Key.F1)
        // With the key the other system is made; the cloud comes after it.
        var most = timed(JUMP)
        check(state.world.state == Doing.JUMPING) { "no jump" }
        until("the arrival") {
            if (state.world.state == Doing.JUMPING) most = maxOf(most, timed())
            state.world.state != Doing.JUMPING
        }
        repeat(3) { most = maxOf(most, timed()) }
        report("arrival $n", longArrayOf(most))
    }

    private companion object {
        const val SYSTEM = 0xF6
        const val WHEELS = 0xF9
        const val GALAXY = 0xFA
        const val ONCE = 0xC1
        const val TWICE = 0xC2
        const val FASTER = 0x1C
        const val NOSE_UP = 0x2C
    }
}
