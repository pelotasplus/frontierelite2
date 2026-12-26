package dev.pelotasplus.frontier

import dev.pelotasplus.frontier.Heard.Call
import dev.pelotasplus.frontier.audio.Effect
import dev.pelotasplus.frontier.audio.Tune
import dev.pelotasplus.frontier.draw.view.Look
import dev.pelotasplus.frontier.galaxy.SpaceObject
import dev.pelotasplus.frontier.rules.*
import dev.pelotasplus.frontier.screens.Key
import kotlin.test.*

/** The sounds of a flight that no recording asks for: ways out of a port, targets, attacks, and models that sound. */
internal class FlightSoundsTest : Living() {
    private fun effect(n: Int) = Call(Heard.EFFECT, listOf(n))

    private fun out() = Player(0x201).alone().launch().go(20).press(Player.ENGINE).apply {
        until("the flight") { doing == Doing.BY_HAND }
        until("silence") { shown == null }
        isLeftAlone = false
        heard.take()
    }

    /** What is asked for once; the wind and the messages come when they like. */
    private fun Heard.once() = take().filter { it.slot == Heard.EFFECT }.map { it.given[0] }.filter { it != Effect.WIND && it != Effect.MESSAGE }

    private fun Heard.music() = take().filter { it.slot in setOf(Heard.TUNE, Heard.END_TUNE) }

    private fun Player.ahead(metres: Int) = checkNotNull(rules.shipyard.make(7)).also {
        val nose = state.ship.column(AHEAD)
        it.space = state.ship.space
        it.turning = state.ship.turning
        it.putPlaces(0x2C, LongArray(3) { n -> state.ship.place[n] + metres * 1000L * nose[n] / 0x7FFF })
        it.speed = state.ship.speed
        it.mover = ANOTHERS
    }

    /** From a station in space: five stages with their two kinds of doors, then the gate. */
    @Test fun theWayOutOfAStation() {
        val player = Player(0x201).alone()
        player.heard.take()
        player.launch().until("space") { player.doing == Doing.BY_HAND }
        assertEquals(listOf(Effect.BUTTON, Effect.BUTTON, Effect.STOPS, Effect.STOPS, Effect.LAST_STAGE, Effect.GATE, Effect.STOPS), player.heard.once())
    }

    /** el2m03:1653: cleared and caught. el2m03:16ca: while we are drawn in the gate has opened as far as it goes, once. */
    @Test fun theWayIntoAStation() {
        val player = Player(0x201).alone().leaves()
        player.heard.take()
        player.docks()
        assertEquals(listOf(Effect.STOPS, Effect.STOPS), player.heard.once().filter { it != Effect.BUTTON })
        val again = Player(0x201).alone().leaves()
        again.state.world.stageLeft = 0x70000
        again.state.world.state = Doing.TO_GATE
        again.state.cockpit.isDoorHeard = false
        val station = checkNotNull(again.state.world.station)
        again.heard.take()
        station.put8(0x9F, 2)
        again.go()
        assertEquals(listOf(Effect.GATE), again.heard.once())
        station.put8(0x9F, 2)
        again.go()
        assertEquals(emptyList(), again.heard.once())
    }

    @Test fun aTarget() {
        val player = out()
        val other = player.ahead(1500)
        player.go()
        player.heard.take()
        player.clickOn(other)
        assertEquals(listOf(Effect.TARGET), player.heard.once().filter { it != Effect.BUTTON })
    }

    @Test fun aTargetOnTheMap() {
        val player = out().press(Key.F2, Key.F2).go(3)
        assertTrue(player.state.orbitMap.isHere)
        val x = (4..310 step 6).toList()
        val y = (10..150 step 6).toList()
        for (at in x.flatMap { a -> y.map { a to it } }) {
            player.press(AIM)
            player.heard.take()
            player.click(at.first, at.second)
            if (player.state.world.target != 0) break
        }
        assertTrue(player.state.world.target != 0)
        assertEquals(listOf(Effect.TARGET), player.heard.once())
    }

    @Test fun aPhotograph() {
        val player = out()
        player.rules.missions.photograph()
        assertEquals(listOf(Effect.CAMERA), player.heard.once())
    }

    /** main:2326: only the one that is meant for us. */
    @Test fun aMissileComes() {
        val player = out()
        val other = player.ahead(3000)
        for ((pylon, target, wanted) in listOf(Triple(1, player.state.ship.slot, listOf(Effect.WARNING)), Triple(2, other.slot, emptyList()))) {
            player.heard.take()
            assertTrue(player.rules.missiles.launch(player.state.ship, pylon, target))
            // So near a station the police call as well.
            assertEquals(wanted, player.heard.once().filter { it != Effect.CALL })
        }
    }

    /** el2m11:1c81: both switches, or silence. */
    @Test fun anAttack() {
        for ((music, fights) in listOf(true to true, true to false, false to true)) {
            val player = out()
            player.state.preferences.hasMusic = music
            player.state.preferences.hasMusicInFights = fights
            player.ahead(60_000).also {
                it.goal = player.state.world.ship
                it.owner = 0xFB
                it.order = Order.NEW_AIM
            }
            player.heard.take()
            player.press(0xC3).until("the attack", 3000) { player.shown == UNDER_ATTACK }
            val calls = player.heard.take()
            assertTrue(effect(Effect.WARNING) in calls)
            val wanted = if (music && fights) Call(Heard.TUNE, listOf(Tune.ANY_OF_SIX)) else Call(Heard.END_TUNE, emptyList())
            assertEquals(listOf(wanted), calls.filter { it.slot in setOf(Heard.TUNE, Heard.END_TUNE) }.take(1))
        }
    }

    /** The step 0f of a model, all the way from the view to the slot: near it is louder, and from far away nothing is asked for. */
    @Test fun aModelThatSounds() {
        fun loudness(metres: Int): List<Int> {
            val player = out()
            while (player.state.world.look != Look.AHEAD) player.press(Key.F1)
            player.ahead(metres).put16(0x5A, SOUNDS)
            player.heard.take()
            player.go()
            return player.heard.take().filter { it.slot == Heard.LOUD }.onEach { assertEquals(0x10, it.given[0]) }.map { it.given[1] }
        }
        val near = loudness(300)
        val far = loudness(1500)
        assertTrue(near.single() > far.single(), "$near $far")
        assertEquals(emptyList(), loudness(30_000))
    }

    private companion object {
        const val AHEAD = 2
        const val AIM = 0xFA
        const val UNDER_ATTACK = 0x98AC
        /** A building of ports on the ground. */
        const val SOUNDS = 0x144
    }
}
