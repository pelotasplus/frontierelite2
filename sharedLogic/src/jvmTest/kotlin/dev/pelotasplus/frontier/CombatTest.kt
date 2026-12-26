package dev.pelotasplus.frontier

import dev.pelotasplus.frontier.draw.view.plus
import dev.pelotasplus.frontier.galaxy.SpaceObject
import dev.pelotasplus.frontier.game.Rules
import dev.pelotasplus.frontier.rules.*
import dev.pelotasplus.frontier.rules.ships.Loose
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Shots, missiles and the end of our ship, as single calls of the original's routines and in small scenes of our own. */
class CombatTest {
    private val performer = Performer()
    private val state = performer.state

    private fun check(set: String, call: String, count: Int, held: Int = 0) {
        val kept = Reference.calls(set, "step5")
        val calls = kept.cases.filter { it.call == call }
        assertEquals(count, calls.size)
        val before = performer.heldBack.size
        val wrong = performer.wrong(kept, calls)
        assertTrue(wrong.isEmpty(), "${wrong.size} of ${calls.size}\n" + wrong.take(8).joinToString("\n"))
        assertEquals(held, performer.heldBack.size - before, "calls that want something of a later task: ${performer.wanted}")
    }

    @Test fun everyShot() = check("guns", "fire", 1800)

    @Test fun everyTrigger() {
        check("orders", "shoot", 156)
        check("edges", "shoot", 185)
    }

    @Test fun everyMissile() = listOf("launch" to 360, "acts" to 356, "moves" to 735, "ecm" to 164, "bomb" to 185).forEach { (call, count) -> check("missiles", call, count) }

    @Test fun everyDuel() {
        check("duels", "acts", 1246)
        check("duels", "moves", 554)
    }

    @Test fun everyEdge() = listOf("acts" to 340, "moves" to 222, "hit" to 158, "pass" to 150, "slowly" to 38).forEach { (call, count) -> check("edges", call, count) }

    /** Two ships in the open, a kilometre from each other, nobody else near, and all things that are not theirs gone. */
    private class Range {
        val rules = Rules(State.of(Original.program), Recorded.scenery)
        val state = rules.state
        val ship: SpaceObject
        val other: SpaceObject

        init {
            state.load(Reference.calls("missiles", "step5").bases[0])
            for (thing in state.things) if (thing.slot != state.world.ship && thing.mover != A_BODY) thing.flag = 0
            ship = state.ship
            state.world.state = Doing.BY_HAND
            state.world.step = 2 * 994
            ship.put32(0xAC, 0x82828282.toInt())
            other = checkNotNull(state.add(0x4F, ship))
            other.mover = ANOTHERS
            other.owner = 1
            other.order = Order.FLY
            other.put8(0xAC, 0x82)
            ship.putPlaces(0x2C, longArrayOf(1L shl 45, 1L shl 45, 1L shl 45))
            other.putPlaces(0x2C, ship.place + longArrayOf(0, 0, 1_000_000))
            for (one in listOf(ship, other)) one.speed = IntArray(3)
            state.notes.hasFired = true
        }

        val missile get() = state.things.singleOrNull { it.flag != 0 && it.order == Order.MISSILE }
        val clouds get() = state.things.count { it.flag != 0 && it.order == Order.BURST }
        fun fill() { for (thing in state.things) if (thing.flag == 0) thing.flag = 1 }
    }

    @Test fun aMissileWithoutRoom() = with(Range()) {
        fill()
        assertEquals(false, rules.missiles.launch(ship, 1, other.slot))
        assertEquals(0x82, ship.u8(0xAC))
        assertEquals(null, missile)
    }

    @Test fun aTargetThatIsGone() = with(Range()) {
        assertTrue(rules.missiles.launch(ship, 1, other.slot))
        val one = checkNotNull(missile)
        rules.endings.vanish(other)
        rules.ships.think(one.slot, 1)
        assertEquals(null to 1, missile to clouds)
    }

    @Test fun whoFiredItIsGone() = with(Range()) {
        assertTrue(rules.missiles.launch(other, 1, ship.slot))
        val one = checkNotNull(missile)
        assertEquals(other.slot, one.goalInTheEnd)
        rules.endings.vanish(other)
        assertEquals(0, one.goalInTheEnd)
        one.putPlaces(0x2C, ship.place)
        val hull = ship.hull
        rules.ships.think(one.slot, 1)
        assertTrue(ship.hull != hull || ship.flag == 0 || state.world.state == Doing.GONE)
        assertEquals(null, missile)
    }

    @Test fun itSparesWhoFiredItTwice() = with(Range()) {
        assertTrue(rules.missiles.launch(ship, 1, ship.slot))
        val one = checkNotNull(missile)
        one.putPlaces(0x2C, ship.place)
        ship.hull = 5000
        ship.shield = 0
        repeat(2) { rules.ships.think(one.slot, 1) }
        assertEquals(5000, ship.hull)
        rules.ships.think(one.slot, 1)
        assertEquals(4800, ship.hull)
    }

    /** The original goes on with what is no thing; here the missile is only gone. */
    @Test fun aBaseWithoutRoomForItsCloud() = with(Range()) {
        ship.put8(0xAC, 0x85)
        val base = checkNotNull(state.add(0x4D, other, 0x8E))
        assertTrue(rules.missiles.launch(ship, 1, base.slot))
        val one = checkNotNull(missile)
        state.contracts.count = 1
        val at = 0x4FE3
        state.world.data[at] = 5
        for (k in 0..3) state.world.data[at + 2 + k] = state.world.data[0x208B + k]
        state.world.data[at + 0x0E] = base.slot.toByte()
        one.putPlaces(0x2C, base.place)
        one.put16(0x74, 5)
        fill()
        rules.ships.think(one.slot, 1)
        assertEquals(null, missile)
        assertEquals(0x8E, base.model)
    }

    /** The place is written one byte before thing 0, and that is then hit: the original's answer, and no end of the game. */
    @Test fun oreWithoutRoom() {
        val kept = Reference.calls("guns", "step5")
        state.load(kept.bases[0])
        for (thing in state.things) if (thing.flag == 0) thing.flag = 1
        for (thing in state.things) thing.flag = thing.flag and State.PASSING.inv() or 1
        val rock = state.things[0x30]
        rock.kind = 0x7C
        val before = state.things.drop(1).map { it.bytes.copyOf() }
        val last = performer.rules.guns.mine(state.ship, rock, longArrayOf(1, -2, 1L shl 40))
        assertEquals(0, last.flag)
        assertContentEquals(longArrayOf(1, -2, 1L shl 40), state.things[0].places(0x2B))
        for ((n, bytes) in before.withIndex()) assertContentEquals(bytes, state.things[n + 1].bytes)
        assertTrue(state.things.none { it.model == Loose.CARGO && it.places(0x2C)[0] == 1L })
    }
}
