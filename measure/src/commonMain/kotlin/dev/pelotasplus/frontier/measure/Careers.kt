package dev.pelotasplus.frontier.measure

import dev.pelotasplus.frontier.data.Fields
import dev.pelotasplus.frontier.data.Program
import dev.pelotasplus.frontier.draw.view.Look
import dev.pelotasplus.frontier.draw.view.Scenery
import dev.pelotasplus.frontier.rules.Contracts
import dev.pelotasplus.frontier.rules.Doing
import dev.pelotasplus.frontier.rules.desk.Desk
import dev.pelotasplus.frontier.rules.desk.StatusBook
import dev.pelotasplus.frontier.rules.trade.Machines
import dev.pelotasplus.frontier.screens.Key

/** What a career brings: a base and its ships, machines at work, contracts that wait in a system, somebody who speaks of another, and passengers who pay. */
internal class Careers(program: Program, scenery: Scenery) : Played(program, scenery) {
    private val data get() = Fields(state.world.data)

    fun measure() {
        contractsElsewhere()
        nearABase()
        machines()
        talks()
        settling()
    }

    /** All six are to be done where we go; the slowest pass is that in which the other system is made. */
    private fun contractsElsewhere() {
        // Once only to learn the name of a body there that has a port.
        arrives(ByteArray(0))
        val planet = state.things[state.things[state.ports.slot(0)].bytes[SPACE].toInt()].name
        report("arrival with six contracts", arrives(planet))
        check(bases.size == Contracts.MOST) { "${bases.size} bases" }
    }

    private val bases get() = state.things.filter { it.flag != 0 && it.bytes[MOVER] == A_BASE }

    private fun arrives(place: ByteArray): LongArray {
        start(LAVE)
        press(Key.F4, LAUNCH)
        until("the flight") { state.world.state == Doing.BY_HAND }
        findStar()
        state.contracts.count = Contracts.MOST
        for (n in 0..<Contracts.MOST) contract(n, state.goal.star, place)
        press(Key.F1)
        var most = timed(JUMP)
        check(state.world.state == Doing.JUMPING) { "no jump" }
        until("the arrival") {
            if (state.world.state == Doing.JUMPING) most = maxOf(most, timed())
            state.world.state != Doing.JUMPING
        }
        return LongArray(60) { timed() }.also { it[0] = maxOf(it[0], most) }
    }

    /** A base is to be bombed; each stands elsewhere. */
    private fun contract(n: Int, star: Int, place: ByteArray) {
        val at = CONTRACT + CONTRACT_SIZE * n
        state.world.data.fill(0, at, at + CONTRACT_SIZE)
        state.world.data[at] = A_BOMBING
        for ((from, value) in listOf(2 to star, 6 to 0x1234_5678 * n, 0x0A to state.world.day + 30, 0x26 to state.here.star)) data.longs(at + from, 1)[0] = value
        place.copyInto(state.world.data, at + Contracts.PLACE)
    }

    /** Low over one of them, until ships have left it. */
    private fun nearABase() {
        val base = bases.first()
        val ship = state.ship
        val lies = Fields(base.bytes).words(0, 9)
        val from = Fields(base.bytes).longs(PLACE, 6)
        val to = Fields(ship.bytes).longs(PLACE, 6)
        for (n in 0..2) {
            val old = (from[n].toLong() and 0xFFFFFFFFL) or (from[n + 3].toLong() shl 32)
            val new = old + 2_000_000L * lies[3 * n + 1].toShort() / 0x7FFF - 5_000_000L * lies[3 * n + 2].toShort() / 0x7FFF
            to[n] = new.toInt()
            to[n + 3] = (new shr 32).toInt()
        }
        base.bytes.copyInto(ship.bytes, 0, 0, 0x12)
        for (at in intArrayOf(SPACE, TURNS)) ship.bytes[at] = base.bytes[at]
        while (state.world.look != Look.AHEAD) press(Key.F1)
        val before = state.things.count { it.flag != 0 }
        until("ships of the base") {
            Fields(ship.bytes).words(HULL, 1)[0] = 30_000
            state.things.count { it.flag != 0 } >= before + 3
        }
        report("three ships of a base", LongArray(60) {
            Fields(ship.bytes).words(HULL, 1)[0] = 30_000
            timed()
        })
    }

    private fun machines() {
        start(MARS)
        data.words(MACHINES, 1)[0] = Machines.MOST
        state.notes.machinesAboard = Machines.MOST
        press(Key.F1)
        // Where there is a port it would not be allowed; how long it takes is the same.
        fun placed() = state.things.filter { it.flag != 0 && it.model == A_MACHINE }
        repeat(2 * Machines.MOST) {
            state.world.state = Doing.LANDED
            // Those that stand there keep still, or the key would take one in again.
            for (machine in placed()) machine.bytes[MOVER] = 0
            state.notes.isMachineNear = false
            press(SET_DOWN)
        }
        for (machine in placed()) machine.bytes[MOVER] = BY_ITSELF
        check(placed().size == Machines.MOST) { "${placed().size} machines, ${state.notes.machinesAboard} on board" }
        while (state.world.look != Look.OUTSIDE) press(Key.F1)
        sixty("ten machines at work")
    }

    /** Each time somebody wants a merchant killed, who will be in another system: that one is made to know in which of its ports. */
    private fun talks() {
        start(LAVE)
        state.career.score = 0x7FFF_FFFF
        val port = state.ports.all.first { it.slot == state.world.station?.slot }
        report("talk about another system", LongArray(60) {
            press(Key.F1)
            port.adverts = 1
            val at = port.at + ADVERTS
            data.words(at, 4).let { list -> intArrayOf(A_KILLING, 0, 900, 20).forEachIndexed { n, value -> list[n] = value } }
            data.longs(at + 8, 2).let { list -> list[0] = LARGEST; list[1] = 0x1234 + it }
            press(Key.F4, BOARD)
            timed('1'.code).also { check(state.desk.page == Desk.ANSWERS) { "nobody speaks" } }
        })
    }

    private fun settling() {
        start(LAVE)
        state.status.clients = 5
        for (n in 0..<5) data.longs(0x4C1D + 0x10 * n, 4).let { it[0] = 400; it[1] = state.here.star; it[2] = state.world.day + 9; it[3] = 0x1234 + n }
        state.hold.passengers = 5
        state.status.next = StatusBook.CLIENTS
        press(Key.F3)
        check(state.status.page == StatusBook.CLIENTS) { "no page" }
        state.status.isSettling = true
        state.status.settlesIn = 0
        // One after the other, and some time between them: more than sixty passes.
        val took = ArrayList<Long>()
        while (state.status.clients != 0) {
            check(took.size < MOST) { "${state.status.clients} are left" }
            took += timed()
        }
        report("five passengers pay", took.toLongArray())
    }

    private companion object {
        const val ADVERTS = 0x7E
        const val CONTRACT = 0x4FE3
        const val CONTRACT_SIZE = 0x2A
        const val A_BOMBING: Byte = 0x16
        const val MACHINES = 0x518F
        const val SET_DOWN = 'd'.code
        const val A_MACHINE = 0x78
        const val BOARD = '3'.code
        const val A_KILLING = 0x981E
        // Where it stands in a thing.
        const val PLACE = 0x2C
        const val SPACE = 0x44
        const val TURNS = 0x45
        const val MOVER = 0x5E
        const val HULL = 0xB8
        const val A_BASE: Byte = 0x0E
        const val BY_ITSELF: Byte = 0x11
        const val LARGEST = -1459239544
    }
}
