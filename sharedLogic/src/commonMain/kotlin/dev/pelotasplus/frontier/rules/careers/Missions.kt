package dev.pelotasplus.frontier.rules.careers

import dev.pelotasplus.frontier.audio.Effect
import dev.pelotasplus.frontier.draw.view.plus
import dev.pelotasplus.frontier.galaxy.Orbits
import dev.pelotasplus.frontier.galaxy.SpaceObject
import dev.pelotasplus.frontier.numbers.s16
import dev.pelotasplus.frontier.rules.*
import dev.pelotasplus.frontier.rules.ships.Berths
import dev.pelotasplus.frontier.rules.travel.Traffic

/** Contracts, six at most: somebody to be killed, a base to be photographed or bombed (el2m14). */
class Missions(private val state: State, private val traffic: Traffic, private val berths: Berths, private val orbits: Orbits, private val ranks: Ranks) {
    private val contracts = state.contracts
    private val world = state.world
    private val tables = state.program["el2m14"]
    private val template = SpaceObject(tables.copy(TEMPLATE, SpaceObject.SIZE), 0, 0)

    val isFull: Boolean get() = contracts.count >= Contracts.MOST

    /**
     * What was agreed to here. [sort] has a number in its upper half; [model] is the ship of who is to be killed, and null for a base; the
     * [place] is a port or a body.
     */
    fun take(sort: Int, star: Int, date: Int, seed: Int, pay: Int, model: Int?, place: ByteArray) {
        contracts[contracts.count].let {
            it.put8(SORT, sort)
            it.put8(DONE, 0)
            it.put32(STAR, star)
            it.put32(SEED, seed)
            it.put32(DATE, date)
            if (model == null) it.put8(BASE, 0) else it.put16(MODEL, model)
            it.put16(PAY, pay)
            it.put(Contracts.PLACE, (place + 0).copyOf(minOf(place.size + 1, HOME - Contracts.PLACE)))
            it.put32(HOME, state.here.star)
        }
        contracts.count++
    }

    private fun sort(contract: Listed) = contract.u8(SORT) and 0x0F

    /** ORIGINAL BUG: the hour of the last day is compared with the victim's number. */
    private fun isOver(contract: Listed, least: Int): Boolean {
        val date = contract.i32(DATE)
        return world.day.toUInt() > date.toUInt() || world.day == date && world.clock.toUInt().toLong() >= contract.i32(SEED).toUInt().toLong() + least
    }

    // ---------------------------------------------------------- where it is to be done

    /**
     * el2m14:1ebb, in a new system. ORIGINAL BUG: a victim that is dead stands there again when we come back before his day.
     */
    fun appear() {
        for (k in 0..<contracts.count) {
            val contract = contracts[k]
            if (contract.i32(STAR) != state.here.star) continue
            val sort = sort(contract)
            if (sort > BOMBING || sort <= KILLING && isOver(contract, 1)) continue
            val place = named(contract) ?: continue
            // The model of no ship, in a changed file: nobody comes.
            if (sort <= KILLING && !state.isShip(contract.u16(MODEL))) continue
            if (sort <= KILLING) traffic.victim(place, contract.u16(MODEL), contract.i32(SEED), contract.i32(DATE)) else base(contract, place)
        }
    }

    /** el2m14:2133: the last thing with the name that the contract has. */
    private fun named(contract: Listed): SpaceObject? {
        val wanted = contract.text(Contracts.PLACE).let { it.copyOf(minOf(it.size, HOME - Contracts.PLACE)) }
        val thing = state.named(wanted)
        state.status.found = thing?.number ?: 0
        return thing?.takeIf { it.number != 0 }
    }

    /** el2m14:1f6f to 2121: a base on the ground of this [body], by the number of the contract. */
    private fun base(contract: Listed, body: SpaceObject) {
        val number = contract.u8(SORT)
        val base = state.add(A_BASE, template, tables.u16(BASES + 2 * (number shr 4))) ?: return
        base.put16(WHOSE, if (number and 1 != 0) IMPERIAL else FEDERAL)
        base.put16(0xA4, 0)
        base.traits = base.traits or ON_THE_GROUND
        base.mover = BY_ITSELF
        base.space = body.number
        val phase = contract.u16(SEED)
        val tilt = contract.u16(SEED + 2)
        base.put16(0x76, tilt)
        base.put16(0x78, phase)
        orbits.stand(base, phase, tilt, body)
        contract.put8(BASE, base.number)
        contract.put8(HOW_NEAR, 0xFF)
    }

    /** el2m14:1203, the base of a mission: a ship starts from it and is after us, while we are near. */
    fun leavesBase(slot: Int) {
        val base = state.things[slot]
        if (base.u8(0x5F) >= NEAR || state.dice.raw() and 0xFFFF >= NOW_AND_THEN) return
        val spot = berths.startingPlace(base, state.dice.below(4))
        val ship = traffic.beside(if (base.u8(WHOSE) == IMPERIAL) Traffic.OF_THE_EMPIRE else Traffic.OF_THE_FEDERATION, spot, Order.FOLLOW) ?: return
        ship.putPlaces(0x2C, ship.place + base.place)
        base.bytes.copyInto(ship.bytes, 0, 0, 0x12)
        ship.space = base.space
        ship.turning = base.turning
        val turned = ship.axes
        ship.speed = IntArray(3) { s16((turned[3 * it + 2] shr 5) + (turned[3 * it + 1] shr 5)) }
    }

    /** el2m03:419d: does the picture show what a contract wants? The nearest one counts. */
    fun photograph() {
        for (k in 0..<contracts.count) {
            val contract = contracts[k]
            val base = contract.u8(BASE)
            if (sort(contract) !in TO_FILM || contract.i32(STAR) != state.here.star || base == 0) continue
            val far = state.things.getOrNull(base)?.u8(0x5F) ?: continue
            if (far > SHARP) continue
            contract.put8(DONE, 0xFF)
            contract.put8(HOW_NEAR, minOf(far, contract.u8(HOW_NEAR)))
        }
        state.sounds.effect(Effect.CAMERA)
        state.say(PICTURE_TAKEN)
    }

    // ---------------------------------------------------------- where it is from

    private class Outcome(val text: Int, val points: Int, val rating: Int, val isPaid: Boolean)

    /** el2m14:215b: every contract that comes from this system. */
    fun settle() {
        var k = 0
        while (k < contracts.count) {
            val contract = contracts[k]
            val end = if (contract.i32(HOME) == state.here.star) outcome(contract) else null
            if (end == null) {
                k++
                continue
            }
            val sort = sort(contract)
            val pay = 10 * contract.u16(PAY)
            if (end.isPaid) state.career.money += pay
            contracts.drop(k)
            ranks.by(tables.u16(OFFICES + 2 * sort), tables.u8(FACES + sort), end.text, c = if (end.isPaid) pay else null)
            if (sort == 0) {
                state.career.score = (state.career.score.toUInt().toLong() + end.rating).coerceAtLeast(0).toInt()
            } else if (end.points < 0) {
                // ORIGINAL BUG, 238f: who fails the Federation loses points with the Empire.
                ranks.promote(Ranks.EMPIRE, end.points)
            } else {
                val medal = tables.u8(MEDALS + sort).toByte() + if (end.points == BEST_PICTURE) 1 else 0
                ranks.promote(if (sort % 2 == 0) Ranks.FEDERATION else Ranks.EMPIRE, end.points, medal)
            }
            state.events(Roster.CHANGED, state.ship)
        }
    }

    /** What becomes of it now; null when it goes on. */
    private fun outcome(contract: Listed): Outcome? {
        val done = contract.u8(DONE)
        val failed = Outcome(FAILED, -5, -0x400, false)
        if (sort(contract) <= KILLING) return when {
            done and 0x80 != 0 -> Outcome(WELL_DONE, 0x0C, 0x200, true)
            done != 0 -> Outcome(TOO_EARLY, -1, -0x200, false)
            isOver(contract, 0) -> failed
            else -> null
        }
        if (world.day.toUInt() > contract.i32(DATE).toUInt()) return if (done != 0) Outcome(TOO_LATE, -1, -0x400, false) else failed
        if (done == 0) return null
        if (sort(contract) > FILMING) return Outcome(WELL_DONE, 0x12, 0, true)
        return if (contract.u8(HOW_NEAR) <= VERY_NEAR) Outcome(GOOD_PICTURE, BEST_PICTURE, 0, true) else Outcome(PICTURE, 0x10, 0, true)
    }

    companion object {
        /** What is wrong with a contract that a saved game holds; null when it can be kept. */
        internal fun trouble(contract: Listed, state: State): String? = contract.u8(SORT).let { number ->
            val sort = number and 0x0F
            when {
                sort > BOMBING -> "the sort $sort"
                sort <= KILLING -> null
                number shr 4 >= KINDS_OF_BASES -> "the base ${number shr 4}"
                contract.u8(BASE) !in state.things.indices -> "its base is ${contract.u8(BASE)}"
                else -> null
            }
        }

        private const val KINDS_OF_BASES = 8

        // The places in a contract.
        private const val SORT = 0
        private const val DONE = 1
        private const val STAR = 2
        private const val SEED = 6
        private const val DATE = 0x0A
        private const val MODEL = 0x0E
        private const val BASE = 0x0E
        private const val HOW_NEAR = 0x0F
        private const val PAY = 0x10
        private const val HOME = 0x26

        /** The last sort of each deed. */
        private const val KILLING = 2
        private const val FILMING = 4
        private const val BOMBING = 6
        private val TO_FILM = 3..4

        private const val TEMPLATE = 0xA3
        private const val BASES = 0x11D7
        private const val OFFICES = 0x11E7
        private const val FACES = 0x11F5
        private const val MEDALS = 0x11FC
        private const val A_BASE = 0x0E
        private const val BY_ITSELF = 0x0E
        private const val ON_THE_GROUND = 0x60
        private const val WHOSE = 0xF6
        private const val IMPERIAL = 0x2A
        private const val FEDERAL = 0x2B
        private const val NEAR = 0x11
        private const val NOW_AND_THEN = 0x1000
        private const val SHARP = 0x0D
        private const val VERY_NEAR = 0x0A
        private const val BEST_PICTURE = 0x14

        private const val FAILED = 0x9C26
        private const val WELL_DONE = 0x9C27
        private const val TOO_EARLY = 0x9C28
        private const val TOO_LATE = 0x9C29
        private const val PICTURE = 0x9C2A
        private const val GOOD_PICTURE = 0x9C2B
        private const val PICTURE_TAKEN = 0x8633
    }
}
