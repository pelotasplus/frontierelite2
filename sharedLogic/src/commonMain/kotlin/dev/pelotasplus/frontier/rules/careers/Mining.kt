package dev.pelotasplus.frontier.rules.careers

import dev.pelotasplus.frontier.draw.view.plus
import dev.pelotasplus.frontier.galaxy.Galaxy
import dev.pelotasplus.frontier.galaxy.SpaceObject
import dev.pelotasplus.frontier.galaxy.StarNumber
import dev.pelotasplus.frontier.numbers.s16
import dev.pelotasplus.frontier.rules.*
import dev.pelotasplus.frontier.rules.flight.Contact
import dev.pelotasplus.frontier.rules.ships.Damage
import dev.pelotasplus.frontier.rules.ships.Endings
import dev.pelotasplus.frontier.rules.ships.Wrecked
import dev.pelotasplus.frontier.rules.trade.Machines
import dev.pelotasplus.frontier.texts.Values

/** The mining machines at work (el2m17). */
class Mining(
    private val state: State, private val machines: Machines, private val contact: Contact, private val galaxy: Galaxy, private val endings: Endings,
) : Wrecked {
    private val notes = state.notes
    private val hold = state.hold
    private val tables = state.program["el2m17"]

    /** DS:0423: whether any machine stands somewhere, as the original marks a module that has work. */
    private var atWork by state.data.u8(0x423)

    /** DS:539b: the machine beside us. */
    private var near by state.data.u8(0x539B)
    internal fun beside(thing: SpaceObject) { near = thing.slot }

    private fun listChanges() {
        state.events(CHANGED, state.ship)
        if (notes.machinesAboard == machines.count) atWork = 0
    }

    /** A machine where our ship is; null without room among the things. */
    private fun onTheGround(): SpaceObject? = state.add(0x0D, state.ourShip ?: state.ship, MACHINE)?.also {
        it.mover = BY_ITSELF
        it.owner = NOBODYS
        it.order = 0
    }

    /** el2m17:067b, entry 7, AX 0: one from the hold is put before the ship and says what is there. */
    fun setDown() {
        val one = machines[machines.onBoard ?: return]
        val thing = onTheGround() ?: return
        thing.door = 0
        val axes = thing.axes
        thing.putPlaces(0x2C, thing.place + LongArray(3) { (4 * axes[3 * it + 2] - axes[3 * it + 1]).toLong() })
        contact.touching(thing, isHard = false)
        hold.room += WEIGHT
        one.put32(Machines.STAR, state.here.star)
        one.put(Machines.PLACE, thing.bytes.copyOfRange(0x2C, 0x44))
        one.put8(Machines.OBJECT, thing.number)
        one.put8(Machines.HELD, 0)
        notes.machinesAboard--
        val body = state.things[thing.space]
        val found = found(body)
        one.put8(Machines.LEFT, found.tonnes)
        one.put8(Machines.WHICH, found.grade)
        state.say(SET_DOWN)
        state.say(ASSESSMENT, values = Values(s16(body.u16(HEAT) - 0x111), found.text))
        one.put(Machines.NAME, (body.name + 0).copyOf(minOf(body.name.size + 1, Machines.LONGEST_NAME)))
        atWork = HAS_WORK
        state.offences(LITTER, null)
    }

    /** What is in the ground: which of the goods, the text about it, and how many tonnes until it is used up; ffh for ever. */
    private class Found(val grade: Int, val text: Int, val tonnes: Int)

    /** el2m17:077c. */
    private fun found(body: SpaceObject): Found {
        val heat = body.u16(HEAT)
        return when {
            heat > 0x1D9 -> Found(0, TOO_HOT, 0)
            heat < 0x32 -> Found(0, TOO_COLD, 0)
            body.model == 0x82 -> Found(0, NO_GROUND, 0)
            body.model == 0x8C -> ICE
            body.model in 0x88..0x90 step 2 -> Found(2, UNDER_ICE, 0xFF)
            heat <= 0x107 && state.dice.raw() < 0 -> ICE
            else -> {
                val people = galaxy.knownFor(StarNumber(state.here.star)).population
                val fewer = if (people == 0) 10 else if (people < 3) 9 else if (people < 0x0E) 8 else if (people < 0x1B) 6 else 4
                val n = state.dice.below(fewer * if (body.s16(0x7C) >= A_LARGE_BODY) 3 else 2)
                val row = GRADES + 6 * (n * n shr 5)
                Found(tables.u16(row), tables.u16(row + 2), tables.u16(row + 4) and 0xFF)
            }
        }
    }

    /**
     * el2m17:0905, entry 7, AX 1: what is in the hopper of the machine beside us comes into the hold; from an empty one the machine itself,
     * when there is room for its 30 tonnes. ORIGINAL BUG: the message does not say how many tonnes, but what another routine left ([leftover]).
     */
    fun load(leftover: Int = 0) {
        val thing = state.things.getOrNull(near) ?: return
        val one = thing.takeIf { it.model == MACHINE }?.let(machines::of)?.let(machines::get) ?: return
        val held = one.u8(Machines.HELD)
        val room = hold.room - hold.used
        if (held == 0) {
            if (room and 0xFFFF < WEIGHT) return state.say(HOLD_IS_FULL)
            thing.order = COMES_HOME
            notes.isMachineNear = false
            return state.say(COMES_ABOARD)
        }
        val isAll = held <= s16(room)
        val many = if (isAll) held else s16(room)
        val good = tables.u8(GOODS + one.u8(Machines.WHICH))
        hold.used += many
        one.put8(Machines.HELD, held - many)
        hold.add(good, many)
        state.say(if (isAll) ALL_LOADED else SOME_LOADED, values = Values(a = leftover, c = Damage.GOODS + good))
        state.events(CHANGED, state.ship)
    }

    /** el2m14:1a38: a row of the list makes one of this system the target. */
    fun aimAt(n: Int) {
        if (n >= s16(machines.count) || machines[n].i32(Machines.STAR) != state.here.star) return
        state.world.target = machines[n].u8(Machines.OBJECT)
        state.say(TARGET_IS_SET)
    }

    /** el2m17:0549, entry 2: each week a tonne from the ground into the hopper; and a new system. */
    fun event(number: Int) {
        val all = (0..<s16(machines.count)).map(machines::get)
        when (number) {
            A_WEEK -> for (one in all) if (one.u8(Machines.LEFT) != 0 && one.u8(Machines.HELD) < MOST_HELD) {
                one.put8(Machines.LEFT, one.u8(Machines.LEFT) - 1)
                one.put8(Machines.HELD, one.u8(Machines.HELD) + 1)
            }
            A_NEW_SYSTEM -> for (one in all) {
                one.put8(Machines.OBJECT, 0)
                if (one.i32(Machines.STAR) == state.here.star) standsAgain(one)
            }
        }
    }

    /** el2m17:059c: where it was put. */
    private fun standsAgain(one: Listed) {
        val thing = onTheGround() ?: return
        thing.door = UNFOLDED
        thing.turning = 0xFF
        for (n in 0..<24) thing.put8(0x2C + n, one.u8(Machines.PLACE + n))
        one.put8(Machines.OBJECT, thing.number)
        state.named(one.text(Machines.NAME).let { it.copyOf(minOf(it.size, Machines.LONGEST_NAME)) })?.let { thing.space = it.slot }
        contact.touching(thing, isHard = false)
    }

    /** el2m17:0a6b, entry 5, each picture: it unfolds and folds up; beside us it can be loaded. */
    fun moves(slot: Int) {
        val thing = state.things[slot]
        val step = state.world.step ushr 2 and 0xFFFF
        val now = thing.door
        if (thing.order == 0) {
            thing.door = minOf(now + step, UNFOLDED)
            if (thing.u8(0x5F) <= BESIDE_US && state.world.state == Doing.LANDED) {
                near = slot
                if (!notes.isMachineNear) {
                    notes.isMachineNear = true
                    state.events(CHANGED, state.ship)
                }
            }
            return
        }
        thing.door = now - step
        if (now >= step) return
        val one = machines[machines.of(thing) ?: return]
        one.put32(Machines.STAR, 0)
        notes.machinesAboard++
        hold.room -= WEIGHT
        state.say(IS_ABOARD)
        thing.kind = FOLDED
        endings.vanish(thing)
        listChanges()
    }

    /** el2m17:0b17, entry 11: one that is destroyed goes out of the list. */
    override fun isGone(thing: SpaceObject) {
        if (thing.model != MACHINE) return
        machines.remove(machines.of(thing) ?: return)
        listChanges()
    }

    private companion object {
        const val MACHINE = 0x78
        const val FOLDED = 0xC2
        const val BY_ITSELF = 0x11
        const val NOBODYS = 0xF9
        const val WEIGHT = 30
        const val MOST_HELD = 10
        const val UNFOLDED = 0xFFFF
        const val COMES_HOME = 0xFF
        const val BESIDE_US = 5
        const val HAS_WORK = 0x16
        const val LITTER = 4
        const val A_NEW_SYSTEM = 2
        const val A_WEEK = 0x10
        /** What the pages show of our load has changed. */
        const val CHANGED = 0x17

        const val HEAT = 0xB6
        const val A_LARGE_BODY = 0x1D
        const val GRADES = 0xA3
        const val GOODS = 0x145
        const val TOO_HOT = 0xA212
        const val TOO_COLD = 0xA213
        const val NO_GROUND = 0xA214
        const val UNDER_ICE = 0xA216
        val ICE = Found(2, 0xA215, 0xFF)

        const val HOLD_IS_FULL = 0x98CC
        const val TARGET_IS_SET = 0xA20B
        const val SET_DOWN = 0xA20C
        const val COMES_ABOARD = 0xA20D
        const val IS_ABOARD = 0xA20E
        const val ALL_LOADED = 0xA20F
        const val SOME_LOADED = 0xA210
        const val ASSESSMENT = 0xA211
    }
}
