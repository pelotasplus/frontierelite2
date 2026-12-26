package dev.pelotasplus.frontier.rules.travel

import dev.pelotasplus.frontier.draw.view.plus
import dev.pelotasplus.frontier.galaxy.Galaxy
import dev.pelotasplus.frontier.galaxy.SpaceObject
import dev.pelotasplus.frontier.galaxy.StarNumber
import dev.pelotasplus.frontier.numbers.s16
import dev.pelotasplus.frontier.rules.*
import dev.pelotasplus.frontier.rules.flight.Contact
import dev.pelotasplus.frontier.rules.flight.Laws
import dev.pelotasplus.frontier.rules.ships.Berths
import dev.pelotasplus.frontier.rules.ships.Endings
import dev.pelotasplus.frontier.rules.ships.Reach
import dev.pelotasplus.frontier.rules.trade.Ports

/**
 * The ships that the game makes: traders, traffic at the starports, pirates in groups, and those that come along through hyperspace
 * (entries 0 and 2 of el2m11).
 */
class Traffic(
    private val state: State, private val galaxy: Galaxy, private val laws: Laws, private val contact: Contact, private val berths: Berths,
    private val endings: Endings, private val reach: Reach, private val afar: Afar, private val shipyard: Shipyard,
) {
    private val world = state.world
    private val dice = state.dice
    private val tables = state.program["el2m11"]

    /** DS:4651: this is only the traffic of a new week, in a system where there is some. */
    internal var isNewWeek by state.data.bit(0x4651, 0)

    /** The clock some time from now: 32 random bits, shifted. */
    private fun later(ship: SpaceObject, bits: Int) { ship.time = state.now + (dice.raw().toUInt().toLong() shl bits) }

    /** el2m11:0a4a: comes out of hyperspace within three days, bound for a port here. */
    private fun trader() {
        val ship = shipyard.make(Ports.TRADER) ?: return
        afar.put(ship, AXIS, FAR)
        ship.order = Order.JUMP
        ship.orderThen = Order.START
        val port = endings.anyPort() ?: return state.remove(ship)
        ship.goalInTheEnd = port.number
        later(ship, 2)
        if (!reach.pick(ship)) return state.remove(ship)
        ship.flag = 2
    }

    /** el2m11:0ad8: stands in a port and leaves within sixteen days. */
    private fun docked() {
        val ship = shipyard.make(Ports.TRADER) ?: return
        val station = endings.anyPort()
        if (station == null || !settles(ship, station)) state.remove(ship)
    }

    private fun isInBerth(ship: SpaceObject, station: SpaceObject): Boolean {
        if (station.traits and Trait.ON_THE_GROUND != 0) {
            station.bytes.copyInto(ship.bytes, 0x2C, 0x2C, 0x44)
            station.bytes.copyInto(ship.bytes, 0, 0, 0x12)
            ship.space = station.space
        } else ship.space = station.number
        ship.turning = 0xFF
        val berth = berths.reserve(ship.number, station) ?: return false
        ship.putPlaces(0x2C, ship.place + LongArray(3) { berth.place[it].toLong() })
        return true
    }

    /**
     * el2m11:0af8. ORIGINAL BUG: whether the ship can be seen is asked of what it touched last, which on the ground is the planet,
     * and not of the port.
     */
    private fun settles(ship: SpaceObject, station: SpaceObject): Boolean {
        if (!isInBerth(ship, station)) return false
        ship.order = Order.DOCKED
        ship.goalInTheEnd = 0
        ship.goal = station.number
        later(ship, 4)
        isSeenOrNot(ship)
        return true
    }

    private fun isSeenOrNot(ship: SpaceObject) {
        val last = contact.touching(ship, isHard = false).other
        ship.flag = if (last != null && last.traits and Trait.INSIDE != 0) 0x4E else 2
    }

    /**
     * el2m11:04ad, sort 6: who is to be killed stands in this [port] from its [date] on. ORIGINAL BUG: the hour he starts at is made of his number,
     * so nobody can know it.
     */
    fun victim(port: SpaceObject, model: Int, seed: Int, date: Int) {
        val ship = shipyard.make(Ports.A_TARGET, model = model) ?: return
        ship.seed = seed.rotateLeft(16)
        (state.names.of(PLATE, seed) + 0).copyInto(ship.bytes, 0xF6)
        if (!isInBerth(ship, port)) return state.remove(ship)
        ship.order = Order.DOCKED
        ship.put8(0xEE, NOT_YET)
        ship.goalInTheEnd = 0
        ship.goal = port.number
        ship.put32(0x7E, seed)
        ship.put32(0x82, date)
        isSeenOrNot(ship)
    }

    /** el2m11:03f2, sorts 1 to 4: a ship that is after us, far away. [seed] is whom it wants something from. */
    fun pursuer(sort: Int, seed: Int) {
        val ship = shipyard.make(AFTER_US.getValue(sort)) ?: return
        afar.put(ship, AXIS, NOT_SO_FAR)
        ship.order = Order.DELIVER
        ship.goal = world.ship
        ship.bounty = seed
        val a = s16(dice.raw()) shr 3
        val b = s16(dice.second) shr 3
        ship.aim = intArrayOf(a, b, a)
    }

    /** el2m11:0d28: what it was promised for the player. */
    private fun hunts(ship: SpaceObject, first: Int) {
        ship.bounty = tables.u16(WARRANTS + first + (dice.raw() and 0x1E))
        ship.owner = LEADER
    }

    /** el2m11:0c57: one alone, a group of three, or, as often as both, none. */
    private fun pirates() {
        val chance = dice.below(4)
        if (chance > 1) return
        val isGroup = chance == 1
        val ship = shipyard.make(if (isGroup) GROUP else LONE) ?: return
        ship.goal = world.ship
        afar.put(ship, AXIS, FAR)
        ship.order = Order.NEW_AIM
        hunts(ship, if (isGroup) 0 else 8)
        if (isGroup) for (aside in intArrayOf(0x186A0, 0x30D40)) {
            val other = shipyard.make(GROUP, ship, ship.model) ?: return
            other.put32(0x2C, other.i32(0x2C) + aside)
            hunts(other, 0)
        }
    }

    /** el2m11:0dc9: a random station in space, by the list of ports. The original looks for ever when the list has none; here it is null then. */
    private fun anyStation(): Int? {
        val many = state.here.stations
        if (many == 0) return null
        val inSpace = (0..PortList.MOST).filter { state.ports.at(it).marks and Port.IN_SPACE != 0 }
        return inSpace.getOrNull(dice.below(many))?.let { state.ports.slot(it) }
    }

    /** el2m11:0d46. */
    private fun atStation() {
        val around = anyStation() ?: return
        val ship = shipyard.make(OF_PLACE) ?: return
        ship.agility = -1
        afar.put(ship, AXIS, NEAR_BODY)
        ship.order = Order.STILL_1
        ship.space = around
    }

    /** el2m11:093d: the traffic of one system, as busy as module 6 has it. */
    fun ordinary() {
        val known = galaxy.knownFor(StarNumber(state.here.star))
        repeat(dice.below(known.trade)) { trader() }
        if (!isNewWeek) {
            val ports = state.ports.count
            val many = if (ports != 0) minOf(dice.below(4 * ports), 25) else null
            repeat(many ?: 0) { docked() }
            if (many != 0) repeat(dice.below(known.trade)) { atStation() }
        }
        repeat(dice.below(if (isNewWeek) known.pirates else 4 * known.pirates)) { pirates() }
        dice.below(known.pirates)
    }

    /** el2m11:0442, sorts 5, 7 and 8: a ship that comes out of a station or a base, at this [spot] from its middle, and is after us. */
    fun beside(sort: Int, spot: IntArray, order: Int): SpaceObject? {
        val ship = shipyard.make(BESIDE.getValue(sort)) ?: return null
        ship.goal = world.ship
        ship.placedAt = 0
        ship.turnedAt = 0
        ship.put16(0xDA, 0xFFF6)
        ship.putPlaces(0x2C, LongArray(3) { spot[it].toLong() })
        ship.order = order
        return ship
    }

    // ------------------------------------------------------------- events

    /** DS:4653: the slots of those who come along; 0 behind the last. */
    private fun along(n: Int) = world.data[ALONG + n].toInt() and 0xFF
    private val allAlong get() = generateSequence(0) { it + 1 }.map(::along).takeWhile { it != 0 }.map { state.things[it] }.toList()

    /** el2m11:06dc: does it come along when the player jumps? */
    private fun comesAlong(thing: SpaceObject): Boolean {
        if (thing.mover != ANOTHERS) return false
        if (thing.owner == FOLLOWS) return true
        if (thing.model == CLOUD) {
            if (thing.s16(0x74) >= 0 || thing.nextStar != state.travel.towards) return false
            thing.put16(0x74, laws.distance(thing, state.ship).second)
            return true
        }
        return thing.owner == LEADER && thing.fitted ushr 24 and 1 != 0 && laws.distance(thing, state.ship).second < 0x10
    }

    private fun listThem() {
        world.data[ALONG] = 0
        var at = ALONG
        for (thing in state.things.reversed()) if (thing.flag != 0 && thing.flag and State.PASSING == 0 && comesAlong(thing)) {
            world.data[at++] = thing.slot.toByte()
            world.data[at] = 0
        }
    }

    /** el2m11:08bb. */
    private fun besideUs(ship: SpaceObject) {
        afar.put(ship, AXIS, NEAR_US)
        ship.putPlaces(0x2C, ship.place + state.ship.place)
    }

    private fun follows(ship: SpaceObject) {
        ship.nextStar = state.here.before
        ship.space = 0
        ship.turning = 0
        ship.placedAt = 0
        if (ship.model == CLOUD) {
            if (ship.owner != FOLLOWS) return cloudFollows(ship)
            ship.order = ship.orderThen
            ship.kind = ship.kindBefore
        }
        val found = reach.measure(ship, state.travel.distance, true)
        if (!found.isPossible) return state.remove(ship)
        ship.farthest = found.farthest
        ship.jumpTime = found.time
        besideUs(ship)
        ship.orderThen = ship.order
        ship.order = Order.JUMP
    }

    private fun cloudFollows(ship: SpaceObject) {
        if (ship.s16(0x74) >= 0x0F) afar.put(ship, AXIS, FAR) else besideUs(ship)
        ship.order = Order.ARRIVE
        ship.orderThen = Order.START
        ship.put16(0x74, 0)
        val port = endings.anyPort()
        if (port == null) ship.orderThen = Order.GO else ship.goalInTheEnd = port.number
    }

    /** el2m11:069b, entry 2. */
    fun event(number: Int) {
        when (number) {
            1 -> listThem()
            0x13 -> for (ship in allAlong) ship.flag = 0x0A
            2 -> {
                for (ship in allAlong) follows(ship)
                isNewWeek = false
                ordinary()
            }
            0x10 -> if (world.state != Doing.JUMPING) {
                isNewWeek = true
                ordinary()
            }
        }
    }

    internal companion object {
        /** Sorts of [beside]: from the police, from an Imperial base, from a Federal one; and the kinds of ship they are. */
        const val OF_POLICE = 5
        const val OF_THE_EMPIRE = 7
        const val OF_THE_FEDERATION = 8
        private val BESIDE = mapOf(OF_POLICE to 0x0A, OF_THE_EMPIRE to 4, OF_THE_FEDERATION to 2)
        private val AFTER_US = mapOf(1 to 8, 2 to 4, 3 to 2, 4 to 0x0A)
        /** The kind of name that is a number plate, and the mark of a victim that is still to be killed. */
        const val PLATE = 0x0F
        const val NOT_YET = 0x80
        const val FOLLOWS = 8
        const val LONE = 6
        const val GROUP = 7
        const val OF_PLACE = 0x0B
        const val LEADER = 0xFB
        const val CLOUD = 0xBA
        const val WARRANTS = 0x36C
        const val FAR = 0x33
        const val NOT_SO_FAR = 0x31
        const val NEAR_US = 0x17
        const val NEAR_BODY = 0x18
        const val AXIS = 0x5000
        const val ALONG = 0x4653
    }
}
