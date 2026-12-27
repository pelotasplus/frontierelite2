package dev.pelotasplus.frontier

import dev.pelotasplus.frontier.draw.view.Look
import dev.pelotasplus.frontier.game.FlightScreen
import dev.pelotasplus.frontier.game.Lasting
import dev.pelotasplus.frontier.galaxy.SpaceObject
import dev.pelotasplus.frontier.numbers.s16
import dev.pelotasplus.frontier.rules.*
import dev.pelotasplus.frontier.rules.files.SaveFolder
import dev.pelotasplus.frontier.screens.Input
import dev.pelotasplus.frontier.screens.Key
import dev.pelotasplus.frontier.screens.Next
import dev.pelotasplus.frontier.screens.screenX
import dev.pelotasplus.frontier.screens.screenY

/** A game with its screen, and who plays it: by keys, clicks and the mouse alone. One that is [made] already had no pass yet. */
internal class Player(how: Int = 1, val lasting: Lasting = Lasting(SaveFolder()), val heard: Heard = Heard(), made: FlightScreen? = null) {
    val screen = made ?: FlightScreen(Original.program, Recorded.scenery, how, lasting, heard)
    val state get() = screen.game.state
    val doing get() = state.world.state
    var last: Next = Next.Stay
    val shown get() = state.panel.messageText.takeIf { state.panel.hasMessage }

    init { if (made == null) go() }

    /** Whoever comes after us is gone before he is near: for what has nothing to do with fights. */
    var isLeftAlone = false

    fun alone() = also {
        isLeftAlone = true
        for (thing in hunters) state.remove(thing)
    }

    val hunters get() = state.things.filter { it.flag != 0 && it.mover == ANOTHERS && it.goal == state.world.ship }

    fun pass(input: Input = Input()) = also {
        if (isLeftAlone) alone()
        last = screen.pass(input, 2)
    }
    fun go(passes: Int = 1) = also { repeat(passes) { pass() } }
    fun press(vararg codes: Int) = also { for (code in codes) pass(Input(keys = listOf(code))) }
    fun click(x: Int, y: Int) = pass(Input(clicks = listOf(x to y)))
    fun hold(passes: Int, vararg scans: Int) = also { repeat(passes) { pass(Input(held = scans.toSet())) } }

    fun until(what: String, most: Int = 9000, again: Int = 0, isDone: () -> Boolean) = also {
        var n = 0
        while (!isDone()) {
            check(n++ < most) { "$what never came: state ${doing.toString(16)}, order ${state.ship.order.toString(16)}, message ${shown?.toString(16)}, height ${state.cockpit.height}" }
            if (again != 0 && state.time.pace == TimeWords.NORMAL) press(again) else go()
        }
    }

    fun view() = screen.shown.pixels.copyOfRange(0, 320 * 168)
    fun panel() = screen.shown.pixels.copyOfRange(320 * 168, 64_000)

    /** Turns the view from outside until the pointer can reach the thing, or takes it from the front; then clicks it. */
    fun clickOn(thing: SpaceObject) = also {
        for (look in listOf(Look.AHEAD, Look.REAR, Look.OUTSIDE)) {
            while (state.world.look != look) press(Key.F1)
            repeat(40) {
                if (thing.flag and 0x28 == 8 && thing.screenX in 0..316 && thing.screenY in 6..155) {
                    // Its own mark; where another thing is as near, that one may be meant.
                    repeat(4) {
                        if (state.world.target != thing.slot) click(s16(thing.screenX), s16(thing.screenY))
                    }
                    if (state.world.target == thing.slot) return@also
                }
                if (look == Look.OUTSIDE) hold(3, 0xCB) else go()
            }
        }
        error("${thing.name.decodeToString()} is nowhere to be seen")
    }

    /** As if the ground were there. */
    fun crash() = screen.game.rules.damage.hurt(state.ship, 0x100_0000, state.world.ship)

    /** Out of the port and away from it. */
    fun away() = also {
        launch()
        go(20)
        press(ENGINE)
        until("the flight", 4000) { doing == Doing.BY_HAND || state.cockpit.height > 150_000 }
        press(WHEELS)
        // The nose up, then faster.
        hold(17, FASTER, LETTER_Z)
        until("speed", 500) { hold(1, FASTER); state.cockpit.speedSet > 20_000 }
        until("height", again = 0xC2) { state.cockpit.height > 60_000_000 }
        press(0xC1)
    }

    /** The day of the question about the manual comes: the clerk is a policeman, and waits for a letter. */
    fun asked() = also {
        state.time.sinceStart = state.law.trust
        screen.game.rules.events.send(5, state.ship)
        press(Key.F4)
    }

    /** At the desk the first row asks for the start, and the view opens by itself. */
    fun launch() = press(Key.F4, '1'.code)

    /** A name or anything else, letter by letter. */
    fun type(text: String) = press(*text.map { it.code }.toIntArray())

    /** Somebody after us, so far ahead. */
    fun hunter(metres: Int, kind: Int = 7) = checkNotNull(screen.game.rules.shipyard.make(kind)).also {
        val nose = state.ship.column(AHEAD)
        it.space = state.ship.space
        it.turning = state.ship.turning
        it.goal = state.world.ship
        it.owner = 0xFB
        it.order = Order.NEW_AIM
        it.putPlaces(0x2C, LongArray(3) { n -> state.ship.place[n] + metres * 1000L * nose[n] / 0x7FFF })
        it.speed = state.ship.speed
        it.put8(0xA8, BEAM)
    }

    companion object {
        /** Out of the station at Lave and a little away, with nobody after us yet. */
        fun out(clock: Int? = null) = Player(0x201).alone().also { if (clock != null) it.state.world.clock = clock }.launch().go(20).press(ENGINE).apply {
            until("the flight") { doing == Doing.BY_HAND }
            until("silence") { shown == null }
            isLeftAlone = false
        }

        const val BEAM = 0x9A
        const val ENGINE = 0xF7
        const val WHEELS = 0xF9
        private const val FASTER = 0x1C
        private const val LETTER_Z = 0x2C
    }
}
