package dev.pelotasplus.frontier

import dev.pelotasplus.frontier.data.Fields
import dev.pelotasplus.frontier.data.SaveFile
import dev.pelotasplus.frontier.rules.*
import dev.pelotasplus.frontier.rules.files.Health
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull

/** What [Health] asks a saved game for. */
class AskedTest {
    private val health = Health(Original.program)
    private val file = Reference.head("saves", "step4").list("cases").map { Case(it.obj) }.first { it.name == "0OWN4._01" }.bytes("file")

    private fun state() = State.of(Original.program)
    private fun read() = assertNotNull(SaveFile.read(file))

    /** What would lead out of a table, each at its place: every one of these is refused, and what is just inside is not. */
    @Test fun whatIsAsked() {
        fun trouble(change: State.() -> Unit) = health.trouble(state().apply { take(read()) }.apply(change).toSave())
        fun asked(address: String, isBad: State.() -> Unit, isGood: State.() -> Unit = {}) {
            assertEquals(address, trouble(isBad)?.substringBefore(": "))
            assertEquals(null, trouble(isGood), address)
        }
        fun data(address: Int, bad: Int, good: Int) =
            asked("DS:${address.toString(16)}", { world.data[address] = bad.toByte() }, { world.data[address] = good.toByte() })
        data(0x2079, 115, 114)
        data(0x2055, 115, 114)
        data(0x2131, 115, 114)
        data(0x2091, 115, 114)
        data(0x21E3, 115, 114)
        data(0x2204, 115, 114)
        data(0x2077, 5, 4)
        data(0x2054, 9, 8)
        data(0x1FD1, 3, 1)
        data(0x2075, 0x74, 0x00)
        data(0x2075, 0x01, 0x04)
        data(0x2247, 19, 1)
        data(0x4FE1, 7, 6)
        asked("DS:4fe1", { contracts.count = -1 })
        data(0x50E1, 21, 20)
        data(0x4BFF, 60, 59)
        data(0x539B, 115, 114)
        data(0x518F, 11, 10)
        data(0x2243, 3, 2)
        asked("DS:516f", { status.offences[2] = 0x800 }, { status.offences[2] = 0x7FF })
        asked("DS:515f", { career.permits = 0x8000 }, { career.permits = 0x7FFF })
        data(0x2109, 0x93, 0x92)
        data(0x5191, 1, 0)
        data(0x4B75, 0x8C, 0x70)
        data(0x4B75, 1, 0x1C)
        asked("DS:2053", { world.ship = 115 })
        for (at in listOf(Doing.CLEARED, Doing.BESIDE, Doing.LAST_STAGE, Doing.BERTHED, Doing.IN_BERTH)) asked("DS:2055", {
            world.state = at
            cockpit.portSlot = things.first { it.flag == 0 }.slot
        }, { cockpit.portSlot = things.first { it.flag == 0 }.slot })
        asked("a port at 115", {
            ports.count = 1
            ports.at(0).slot = 115
        })
        val at = state().apply { take(read()) }.ports.at(0).slot
        fun sale(isBad: State.() -> Unit, isGood: State.() -> Unit) = asked("a port at $at", isBad, isGood)
        sale({ ports.at(0).shipsForSale = 15 }, { ports.at(0).shipsForSale = 0 })
        sale({ ports.at(0).shipsForSale = 0xFFFF }, { ports.at(0).shipsForSale = 0 })
        sale({ ports.at(0).adverts = 19 }, { ports.at(0).adverts = 0 })
        // The board shows the first even of less than none.
        sale({ ports.at(0).run { adverts = 0xFFFF; put16(0x7E, 0x9862) } }, { ports.at(0).adverts = 0 })
        sale({ ports.at(0).run { shipsForSale = 1; put16(0x1A0, 0x15) } }, { ports.at(0).run { shipsForSale = 1; put16(0x1A0, 0x14) } })
        sale({ ports.at(0).run { adverts = 1; put16(0x7E, 0x7F00) } }, { ports.at(0).run { adverts = 1; put16(0x7E, 0) } })
        // An answer in place of an offer: the talk that it belongs to was never begun.
        sale({ ports.at(0).run { adverts = 1; put16(0x7E, 0x9862) } }, { ports.at(0).run { adverts = 1; put16(0x7E, 0x9826) } })
        fun carried(address: String, at: Int, bad: Int, good: Int) =
            asked(address, { carries(this); world.data[at] = bad.toByte() }, { carries(this); world.data[at] = good.toByte() })
        carried("contract 1", 0x4FE3 + 0x2A + 0x12, 0x93, 0x92)
        // A contract that is none, a base that no model is for, and one that is no thing.
        carried("contract 0", 0x4FE3, 0x17, 0x16)
        carried("contract 1", 0x4FE3 + 0x2A, 0x84, 0x74)
        carried("contract 1", 0x4FE3 + 0x2A + 0x0E, 115, 114)
        carried("machine 0", 0x5193 + 0x1E, 115, 114)
        carried("machine 0", 0x5193 + 0x1F, 9, 8)
        // What the forces offer. The list is read to where the lower half of a text is 0, and made shorter to where all of it is: both must be the same.
        fun offers(many: Int, vararg changed: Int): State.() -> Unit = {
            val list = Fields(world.data).longs(0x43A7, 6 * 26)
            for (n in 0..<6 * 26) list[n] = 0
            for (n in 0..<many) intArrayOf(0x9854, 0, 0, 0, 0x994F, 0).forEachIndexed { k, v -> list[6 * n + k] = v }
            for (n in changed.indices step 2) list[changed[n]] = changed[n + 1]
        }
        asked("DS:43a7", offers(26), offers(25))
        asked("DS:43a7", offers(0, 0, 0x10000, 6, 0xFFFF), offers(0, 6, 0xFFFF))
        asked("DS:43a7", offers(2, 12, 0x10000), offers(2, 6, 0x19854))
        asked("offer 1", offers(2, 6, 0x9852, 10, 0x9957), offers(2, 6, 0x9853, 10, 0x9957))
        asked("offer 1", offers(2, 6, 0x9857), offers(2, 6, 0x9855))
        asked("offer 1", offers(2, 10, 0x994E), offers(2, 10, 0x9950))
        asked("offer 1", offers(2, 10, 0x9957), offers(2, 10, 0x9956))
        asked("offer 1", offers(2, 6, 0x9856, 10, 0x99A4), offers(2, 6, 0x9856, 10, 0x99A5))
        asked("offer 1", offers(2, 6, 0x9853, 10, 0xFFFF), offers(2, 6, 0x9853, 10, 0x9957))
        carried("machine 0", 0x5193 + 0x20, 0x1F, 0x20)
        // Things: a body, a station, another ship and ours.
        val before = state().apply { take(read()) }
        val body = before.things.first { it.flag != 0 && it.mover == A_BODY && it.traits and Trait.STATION == 0 }.slot
        val port = before.things.first { it.flag != 0 && it.traits and Trait.STATION != 0 }.slot
        val other = before.things.first { it.flag != 0 && it.mover == ANOTHERS && it.order != Order.ARRIVE }.slot
        val ours = before.world.ship
        fun thing(slot: Int, at: String, isBad: State.() -> Unit, isGood: State.() -> Unit = {}) = asked("thing $slot + $at", isBad, isGood)
        thing(body, "5ah", { things[body].kind = 1 })
        thing(body, "5ah", { things[body].kind = 0 }, {
            things[body].kind = 0
            things[body].flag = 5
        })
        thing(body, "44h", { things[body].space = 115 })
        thing(body, "44h", { things[body].space = body })
        thing(body, "44h", { things[body].space = things.first { it.flag == 0 && it.slot != 0 }.slot })
        thing(body, "f6h", { things[body].bytes.fill(65, 0xF6, 0x10A) }, { things[body].bytes.fill(65, 0xF6, 0x109) })
        fun name(at: Int, letter: Int): State.() -> Unit = { things[body].put8(0xF6 + at, letter) }
        thing(body, "f6h", name(0, 0x1F), name(0, 0x20))
        thing(body, "f6h", name(1, 0x93), name(1, 0x92))
        thing(ours, "a6h", { things[ours].drive = 15 }, { things[ours].drive = 14 })
        thing(other, "5dh", { things[other].put8(0x5D, other - 1) })
        thing(port, "a4h", { things[port].put16(0xA4, 8) }, { things[port].put16(0xA4, 7) })
        thing(other, "d2h", { things[other].goal = 115 }, { things[other].goal = 114 })
        thing(ours, "d2h", { things[ours].goalInTheEnd = 115 }, { things[ours].goalInTheEnd = 114 })
        thing(other, "bah", {
            things[other].order = Order.ARRIVE
            things[other].kindBefore = 1
        }, { things[other].kindBefore = 1 })
        thing(body, "5eh", { things[body].mover = 3 })
        assertEquals("thing $other + flag", trouble { things[other].flag = 0x1F }?.substringBefore(": "))
        assertEquals("$ours + 5ah", trouble { things[ours].kind = 0x62 }?.substringBefore(": "))
        assertEquals("$ours + a7h", trouble { things[ours].put8(0xA7, 5) }?.substringBefore(": "))
        assertEquals("$ours + a7h", trouble { things[ours].put16(0xA7, 0x5001) }?.substringBefore(": "))
        // The fourth gun, too, of a ship that has only one: it is asked for where the view tells.
        assertEquals("$ours + a7h", trouble { things[ours].put8(0xAB, 0x50) }?.substringBefore(": "))
        assertEquals(null, trouble { things[ours].put8(0xAB, 0x48) })
        fun ship(gun: Int, pylon: Int = 0, code: Int = 0): State.() -> Unit = {
            things[other].order = Order.FLY
            things[other].kind = 0
            things[other].put16(0x5A, A_SHIP)
            things[other].put8(0xA8, gun)
            things[other].put8(0xAC + pylon, code)
        }
        thing(other, "a8h", ship(0x50), ship(0x48))
        for (n in 0..7) thing(other, "ach", ship(0, n, 0x86), ship(0, n, 0x85))
        // A cloud that becomes a ship again when it arrives, or after our jump.
        fun cloud(order: Int, gun: Int, code: Int = 0, model: Int = A_SHIP, then: Int = Order.CHASE): State.() -> Unit = {
            ship(gun, 0, code)()
            things[other].order = order
            things[other].kind = 0xBA
            things[other].kindBefore = model
            things[other].orderThen = then
        }
        for (order in listOf(Order.ARRIVE, Order.CLOUD_OUT, Order.JUMP)) {
            thing(other, "a8h", cloud(order, 0x50), cloud(order, 0x48))
            thing(other, "ach", cloud(order, 0, 0x86), cloud(order, 0, 0x85))
            for (then in listOf(Order.MISSILE, Order.MINE)) thing(other, "bah", cloud(order, 0, then = then), cloud(order, 0, model = 0x0C, then = then))
        }
        // It comes along with us, by its owner or since it is on its way to the same star.
        fun along(model: Int, owner: Int, way: Int): State.() -> Unit = {
            cloud(Order.CLOUD_OUT, 0, model = model)()
            things[other].owner = owner
            things[other].put16(0x74, way)
        }
        for ((owner, way) in listOf(8 to 0, 0xFB to 0xFFFF)) thing(other, "bah", along(1, owner, way), along(A_SHIP, owner, way))
        fun missile(order: Int, model: Int): State.() -> Unit = {
            things[other].order = order
            things[other].kind = 0
            things[other].put16(0x5A, model)
        }
        for (order in listOf(Order.MISSILE, Order.MINE)) {
            thing(other, "5ah", missile(order, 4), missile(order, 6))
            thing(other, "5ah", missile(order, 7), missile(order, 0x0C))
            thing(other, "5ah", missile(order, 0x12), missile(order, 0x10))
        }
        for (called in listOf<State.() -> Unit>({ law.isPoliceCalled = true }, { law.policeOut = 1 })) {
            fun by(slot: Int): State.() -> Unit = { called(); policeStation = things[slot] }
            asked("DS:516b", by(body), by(port))
            asked("DS:516b", by(before.things.first { it.flag == 0 && it.slot > 0 }.slot), { law.isPoliceCalled = false; policeStation = things[body] })
        }
        assertEquals(null, trouble { things[ours].put16(0xA7, 0x4F01) })
        assertEquals("$ours + 5eh", trouble { things[ours].mover = ANOTHERS }?.substringBefore(": "))
    }

    private companion object {
        const val A_SHIP = 0x26
    }
}

/** One entry in each list, and a second contract of the other kind. */
internal fun carries(state: State) = with(Fields(state.world.data)) {
    val bytes = state.world.data
    val star = state.here.star
    fun name(at: Int) = "Ada\u0000".encodeToByteArray().copyInto(state.world.data, at)
    state.contracts.count = 2
    for (n in 0..1) {
        val at = 0x4FE3 + 0x2A * n
        bytes[at] = (if (n == 0) 0x11 else 0x04).toByte()
        bytes[at + 1] = 1
        longs(at + 2, 3).let { for ((k, v) in intArrayOf(star, 0x12345, 0x11D5C0).withIndex()) it[k] = v }
        words(at + 0x0E, 2).set(intArrayOf(0x20, 500))
        name(at + 0x12)
        longs(at + 0x26, 1)[0] = star
    }
    state.status.clients = 1
    words(0x4C1D, 2).set(intArrayOf(300, 4))
    longs(0x4C1D + 4, 3).let { for ((k, v) in intArrayOf(star, 0x11D5C0, 0x7654321).withIndex()) it[k] = v }
    state.cockpit.hands = 1
    longs(0x50E3, 1)[0] = 0x7654321
    words(0x50E7, 1)[0] = 80
    words(0x518F, 1)[0] = 1
    longs(0x5193, 1)[0] = star
    name(0x5193 + 0x20)
}
