package dev.pelotasplus.frontier

import dev.pelotasplus.frontier.data.Fields
import dev.pelotasplus.frontier.draw.view.Look
import dev.pelotasplus.frontier.rules.*
import dev.pelotasplus.frontier.rules.desk.StatusBook
import dev.pelotasplus.frontier.rules.trade.Machines
import dev.pelotasplus.frontier.screens.Key
import kotlin.test.*

/** Somebody to be killed, a base to be bombed, and the ground of a planet: careers that need more than a flight. */
internal class ErrandsTest : Living() {
    // ---------------------------------------------------------- contracts

    /** The place in a contract where its thing is. */
    private val Player.base get() = state.contracts[0].u8(0x0E)

    @Test fun aKillingForMoney() {
        val player = Player().alone()
        val state = player.state
        val home = state.here.star
        val star = player.neighbour().number.bits
        state.career.score = 0x10000
        val day = state.world.day + 12
        player.advert(A_KILLING, VICTIM, PAY, day - YEAR_3200, star, VICTIMS_NUMBER).board().say(A_KILLING).say(AGREED_TO_KILL)
        assertEquals(1, state.contracts.count)
        player.jumps(star)
        val victim = state.things.single { it.flag != 0 && it.mover == ANOTHERS && it.i32(0x7E) == VICTIMS_NUMBER }
        assertEquals(Order.DOCKED, victim.order)
        assertTrue(state.things[victim.goal].traits and Trait.STATION != 0)
        // Who is shot at in his berth is warned, and that is too early; on his day he leaves.
        player.until("his day", 9000, 0xC5) { victim.order != Order.DOCKED }
        // As one shot after the other would do it.
        player.rules.damage.hurt(victim, 0x100_0000, state.world.ship)
        assertTrue(state.contracts[0].u8(1) and 0x80 != 0)
        val score = state.career.score
        player.fuel().jumps(home).docks()
        var before = state.career.money
        val heard = player.hears("the pay") {
            if (state.contracts.count != 0) before = state.career.money
            state.contracts.count == 0
        }
        assertTrue(WELL_DONE in heard, heard.map { it.toString(16) }.toString())
        assertEquals(before + 10 * PAY, state.career.money)
        assertEquals(score + 0x200, state.career.score)
    }

    /** A saved game may have a contract without a ship in it: then nobody is there. */
    @Test fun aVictimWithoutAShip() {
        val player = Player().alone()
        val state = player.state
        val port = checkNotNull(state.world.station)
        for (model in listOf(0, 1, 0x13, 0x50, 0xFFFF)) {
            state.contracts.count = 0
            player.rules.missions.take(1, state.here.star, state.world.day + 9, SOMEBODY, PAY, model, port.name)
            val before = state.things.count { it.flag != 0 }
            player.rules.missions.appear()
            assertEquals(port.slot, state.status.found)
            assertEquals(before, state.things.count { it.flag != 0 }, "$model")
            player.go(3)
        }
    }

    @Test fun aBaseIsBombed() {
        val player = Player().alone()
        val state = player.state
        val home = state.here.star
        val reached = player.neighbour().number.bits
        // A system with a base in it.
        val star = listOf(reached, *near(player).toTypedArray()).first { player.rules.elsewhere.base(it, SOMEBODY) != null }
        Fields(state.world.data).longs(0x43A7, 7).let { list ->
            intArrayOf(TO_BOMB, star, state.world.day + 60, PAY, A_FACTORY, SOMEBODY, 0).forEachIndexed { n, value -> list[n] = value }
        }
        // Its first pylon has a missile on it.
        state.ship.put8(0xAC, 0)
        player.advert(FEDERATION, 0, 0, 0, 0, 0).board().say(FEDERATION).say(TO_BOMB).say(I_DO_IT)
        assertEquals(1, state.contracts.count)
        val pylon = (0..7).first { state.ship.u8(0xAC + it) == 0x85 }
        player.jumps(star)
        val base = state.things[player.base]
        // Beside it, a few kilometres up.
        with(state.ship) {
            space = base.space
            turning = base.turning
            val up = base.column(UP)
            putPlaces(0x2C, LongArray(3) { base.place[it] + 8_000L * 1000 * up[it] / 0x7FFF })
            speed = base.speed
        }
        player.isLeftAlone = false
        val before = state.things.filter { it.flag != 0 }.map { it.slot }.toSet()
        player.until("a ship of the base", 3000) { state.things.any { it.flag != 0 && it.slot !in before && it.mover == ANOTHERS && it.goal == state.world.ship } }
        player.alone()
        state.world.target = base.slot
        while (!state.cockpit.isOpen) player.press(Key.F1)
        player.press(0x10 + pylon, 'm'.code)
        player.until("the end of the base", 3000) { state.contracts[0].u8(1) != 0 }
        with(state.ship) { putPlaces(0x2C, LongArray(3) { place[it] * 100 }) }
        player.go(5)
        val points = state.career.forFederation
        player.fuel().jumps(home).docks()
        val heard = player.hears("the thanks") { state.contracts.count == 0 }
        assertEquals(1, heard.count { it == WELL_DONE }, heard.map { it.toString(16) }.toString())
        assertEquals(points + 0x12, state.career.forFederation)
        assertEquals(0, state.contracts.count)
    }

    // ---------------------------------------------------------- mining machines

    @Test fun theMiner() {
        val player = Player(0x101).alone()
        val state = player.state
        player.rules.machines.buy()
        state.hold.room = 40
        // On the ground, and no port around.
        state.world.state = Doing.LANDED
        while (!state.cockpit.isOpen) player.press(Key.F1)
        player.press(D)
        assertEquals(0 to 70, state.notes.machinesAboard to state.hold.room)
        val machine = state.things.single { it.flag != 0 && it.model == 0x78 }
        player.opens(StatusBook.MACHINES)
        val asleep = player.row(0)
        state.world.target = 0
        player.press(0x80)
        assertEquals(machine.slot, state.world.target)
        val one = player.rules.machines[0]
        val inTheGround = one.u8(Machines.LEFT)
        state.world.day = state.world.day.let { it + (7 - (it and 0xFFFF) % 7) % 7 }
        player.nextDay()
        assertEquals(minOf(inTheGround, 1), one.u8(Machines.HELD))
        one.put8(Machines.HELD, 3)
        player.press(Key.F1)
        while (state.world.look != Look.OUTSIDE) player.press(Key.F1)
        player.until("it stands beside us", 100) { state.notes.isMachineNear }
        player.press(D)
        assertEquals(0 to 3, one.u8(Machines.HELD) to state.hold.used)
        player.press(D).until("it is aboard", 1000) { state.notes.machinesAboard == 1 }
        assertEquals(40, state.hold.room)
        assertEquals(0, machine.flag)
        player.opens(StatusBook.MACHINES)
        assertEquals(1, player.rules.machines.count)
        assertNotEquals(asleep, player.row(0), "it is in the hold again")
        // Nothing here any more: the camera, and there is none.
        val said = player.go(200).press(Key.F1).shown
        state.ship.fitted = state.ship.fitted and 4.inv()
        state.world.state = Doing.BY_HAND
        player.press(D)
        assertEquals(said, player.shown)
    }

}
