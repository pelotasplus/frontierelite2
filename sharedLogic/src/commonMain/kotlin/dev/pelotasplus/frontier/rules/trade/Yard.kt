package dev.pelotasplus.frontier.rules.trade

import dev.pelotasplus.frontier.draw.view.plus
import dev.pelotasplus.frontier.galaxy.SpaceObject
import dev.pelotasplus.frontier.numbers.s16
import dev.pelotasplus.frontier.rules.*
import dev.pelotasplus.frontier.rules.ships.Damage

/** What can be mended: the text of its row, which part of its kind, and the price in credits. */
class Repair(val text: Int, val what: Int?, val cost: Int)

/** A ship for sale: its registration, its price and what is still to be paid when ours is given for it, in credits, and the text of its name. */
class ShipForSale(val model: Int, val number: Int, val price: Int, val toPay: Int, val name: Int, val tonnes: Int)

/** The shipyard: el2m12:0371 to 0770, 1892 to 2415 and 2418 to 26bf. [settles] finds what a ship touches that was put on its pad anew. */
class Yard(private val state: State, private val trade: Trade, private val machines: Machines, private val settles: (SpaceObject) -> Unit) {
    private val tables = state.program["el2m12"]
    private val hold = state.hold
    private val cockpit = state.cockpit
    private val ship get() = state.ourShip ?: state.ship

    enum class Service { BOTH, DRIVE, EQUIPMENT }

    /** A row of the shop: price and refund in credits, tonnes, what it is, which one, and how rich a system has it. */
    private inner class Fitting(row: Int) {
        private val at = ROWS + SIZE * row
        val price = tables.u16(at)
        val refund = tables.u16(at + 2)
        val tonnes = tables.u16(at + 4)
        val sort = tables.u8(at + 8)
        val code = tables.u8(at + 10)
        val level = tables.u8(at + 11)
        val bit get() = code xor 0x10 and 31
    }

    // ------------------------------------------------------------------ upgrades

    /** el2m12:18ca: the richer the system, the cheaper, in tenths. */
    val factor get() = state.here.population.let { if (it < 0xB3) 12 else if (it < 0xCC) 11 else if (it < 0xEE) 10 else 9 }

    /** el2m12:18e8: the rows there are here. */
    fun onSale(): List<Int> = (0..<MANY).filter { state.here.population and 0xFF >= Fitting(it).level }

    /** What a row costs here, or brings, in tenths of a credit. */
    fun price(row: Int) = 10 * factor * Fitting(row).price
    fun refund(row: Int) = 10 * factor * Fitting(row).refund
    fun tonnes(row: Int) = Fitting(row).tonnes

    /** el2m12:193e: the text that is said; null when it has to be asked which [mounting] of the ship. */
    fun fit(row: Int, mounting: Int? = null): Int? {
        val what = Fitting(row)
        if (mounting == null) {
            if (price(row).toUInt() > state.career.money.toUInt()) return NO_MONEY
            if (s16(hold.room - hold.used) < s16(what.tonnes)) return NO_ROOM
        }
        when (what.sort) {
            BIT -> {
                val has = ship.fitted
                if (has ushr what.bit and 1 != 0) return HAS_IT
                if (what.bit == SCOOP && state.flightWord(ship.model, 4) and MAY_SCOOP == 0) return NO_SCOOP
                if (what.bit == CARGO_SCOOP && has ushr SCOOP and 1 == 0) return NEEDS_SCOOP
                ship.fitted = has or (1 shl what.bit)
            }
            CABIN -> hold.freeCabins++
            GUN -> {
                val place = mounting ?: if (mountings == 0) return NO_MOUNTING else if (mountings > 1) return null else 0
                if (ship.u8(GUNS + place) != 0) return MOUNTING_TAKEN
                ship.put8(GUNS + place, what.code)
            }
            DRIVE -> {
                if (ship.drive != 0) return HAS_DRIVE
                ship.drive = what.code
                state.notes.isTankEmpty = false
            }
            SHIELD -> ship.shieldMost += ONE_SHIELD
            MISSILE -> {
                val pylon = (s16(state.flightWord(ship.model, 0x12)) - 1 downTo 0).firstOrNull { ship.u8(PYLONS + it) == 0 } ?: return NO_PYLON
                ship.put8(PYLONS + pylon, what.code)
            }
            else -> {
                if (machines.count >= Machines.MOST) return TOO_MANY_MACHINES
                machines.buy()
            }
        }
        hold.room -= what.tonnes
        trade.earn(-price(row))
        return FITTING
    }

    val mountings get() = ship.u8(MOUNTINGS)

    /** el2m12:19d9, the same the other way round. */
    fun remove(row: Int, mounting: Int? = null): Int? {
        val what = Fitting(row)
        when (what.sort) {
            BIT -> {
                if (ship.fitted ushr what.bit and 1 == 0) return NOT_THERE
                ship.fitted = ship.fitted xor (1 shl what.bit)
            }
            CABIN -> {
                if (hold.freeCabins == 0) return NOT_THERE
                if (hold.freeCabins == hold.passengers) return CABINS_IN_USE
                hold.freeCabins--
            }
            GUN -> {
                val place = mounting ?: if (mountings == 0) return NO_MOUNTING else if (mountings > 1) return null else 0
                if (ship.u8(GUNS + place) != what.code) return NOT_THERE
                ship.put8(GUNS + place, 0)
            }
            DRIVE -> {
                if (ship.drive != what.code) return NOT_THERE
                if (state.flightWord(ship.model, USUAL_DRIVE) and BUILT_IN != 0) return DRIVE_BUILT_IN
                ship.drive = 0
                ship.tank = 0
            }
            SHIELD -> {
                if (ship.shieldMost < ONE_SHIELD) return NOT_THERE
                ship.shieldMost -= ONE_SHIELD
            }
            MISSILE -> {
                val pylon = (MOST_PYLONS - 1 downTo 0).firstOrNull { ship.u8(PYLONS + it) == what.code } ?: return NOT_THERE
                ship.put8(PYLONS + pylon, 0)
            }
            else -> if (!machines.sell()) return NOT_THERE
        }
        hold.room += what.tonnes
        trade.earn(refund(row))
        return REMOVING
    }

    // ------------------------------------------------------------------- repairs

    /** el2m12:2465: what is offered. */
    fun repairs(): List<Repair> = buildList {
        val worth = state.flightWord(ship.model, PRICE)
        add(Repair(BOTH_SERVICES, null, 80 * worth))
        add(Repair(DRIVE_SERVICE, cockpit.driveServed, 50 * worth))
        add(Repair(EQUIPMENT_SERVICE, cockpit.served, 50 * worth))
        val gone = 4 * state.mass(ship.model) - ship.hull and 0xFFFF
        if (gone != 0) add(Repair(HULL, 25 * gone, 10))
        if (ship.drive != 0) for (n in 0..5) if (cockpit.pushes[n] == 0) add(Repair(THRUSTER, PUSH_NAMES + n, 100))
        for (n in 31 downTo 0) if (ship.broken ushr (n xor 0x10) and 1 != 0) add(Repair(PART, n, tables.s16(PART_PRICES + 4 * n)))
    }

    /** The text of a part that broke. */
    fun partName(what: Int) = tables.u16(PART_NAMES + 4 * what)

    /** el2m12:256e, 25b7 and 25d6, once it is paid; what is said, null for nothing. */
    fun repair(text: Int, what: Int?): Int? {
        when (text) {
            PART -> {
                val bit = 1 shl (checkNotNull(what) xor 0x10)
                ship.fitted = ship.fitted or bit
                ship.broken = ship.broken and bit.inv()
                return REPAIRED
            }
            HULL -> ship.hull++
            else -> {
                val n = checkNotNull(what) - PUSH_NAMES
                val ahead = state.flightWord(ship.model, 2)
                val push = if (n == 4) state.flightWord(ship.model, 0) else if (n % 2 == 1) ahead else -ahead
                ship.put16(PUSHES + 2 * n, push)
                cockpit.pushes[n] = push
            }
        }
        return null
    }

    /** el2m12:2638, 266c, 2696. */
    fun service(sort: Service): Int {
        if (sort != Service.DRIVE) {
            cockpit.partsAge = NEW
            cockpit.served = state.world.day
        }
        if (sort != Service.EQUIPMENT) {
            cockpit.driveAge = NEW
            cockpit.driveServed = state.world.day
        }
        return if (sort == Service.BOTH) BOTH_DONE else SERVICE_DONE
    }

    // --------------------------------------------------------------------- ships

    /** Other models have something else where a ship has the numbers it flies by. */
    private fun isReal(model: Int) = model in CAPSULE..Damage.LAST_SHIP && state.isShip(model)

    /** el2m12:1f00: what ours is taken for, in credits. ORIGINAL BUG: a better drive counts 9.5 times what it costs here. */
    fun worth(): Int {
        fun ofDrive(drive: Int) = tables.u16(DRIVE_WORTH + 2 * drive)
        return 950 * (state.flightWord(ship.model, PRICE) + ofDrive(ship.drive) - ofDrive(state.flightWord(ship.model, USUAL_DRIVE) and 0xFF) and 0xFFFF)
    }

    /** el2m12:1f4f. */
    fun ships(port: Port): List<ShipForSale> {
        val ours = worth()
        // What is no ship is left out here. Only behind a full list of ports there is such, for a port that found no room in it.
        return (0..<s16(port.shipsForSale)).filter { isReal(port.u16(SHIPS + 4 * it)) }.map { n ->
            val model = port.u16(SHIPS + 4 * n)
            val price = 1000 * state.flightWord(model, PRICE)
            ShipForSale(model, port.u16(SHIPS + 4 * n + 2), price, price - ours, state.flightWord(model, NAME), s16(state.flightWord(model, 8)))
        }
    }

    /**
     * el2m12:2272. ORIGINAL BUG: how many ships there are is read 1d8h behind the list instead of 1d8h behind the record: it is the
     * number of advertisements of the next port. When that is too small the old ship is written over another one, and the one just
     * bought stays for sale.
     */
    private fun placeOf(port: Port, number: Int): Int {
        var left = s16(port.u16(2 * SHIPS + 0x38) - 1)
        var at = SHIPS
        while (port.u16(at + 2) != number) {
            at += 4
            if (--left < 0) break
        }
        return at
    }

    /** el2m12:2243, once it is paid: the hull changes; everything on board is gone but crew and money. */
    fun exchange(port: Port, model: Int, number: Int): Int {
        val ship = ship
        val at = placeOf(port, number)
        val seed = ship.seed.rotateLeft(16)
        port.put16(at, ship.model)
        port.put16(at + 2, if (seed ushr 16 < PLATE) (seed.toUInt() / PLATE.toUInt()).toInt() else seed)
        service(Service.BOTH)
        for ((from, size) in listOf(PYLONS to 8, FITTED to 8, GUNS to 4, SHIELDS to 4)) ship.bytes.fill(0, from, from + size)
        cockpit.handsWanted = cockpit.handsShown - 1
        ship.tank = A_TONNE
        val name = PLATE * number
        ship.seed = name.rotateLeft(16)
        state.fill(ship, model)
        (state.names.of(PLATE_NAME, name) + 0).copyInto(ship.bytes, 0xF6)
        hold.empty(ship.room)
        machines.noneLeft()
        ship.pushes.forEachIndexed { n, push -> cockpit.pushes[n] = push }
        val drive = state.flightWord(model, USUAL_DRIVE)
        driveThere = drive
        if (drive and BUILT_IN == 0) {
            ship.drive = drive and 0xFF
            hold.room -= tables.u16(DRIVE_TONNES + 2 * (drive and 0xFF))
        }
        if (checkNotNull(state.world.station).traits and Trait.INSIDE != 0) {
            val up = ship.column(UP)
            ship.putPlaces(0x2C, ship.place + LongArray(3) { s16(-up[it]).toLong() })
            settles(ship)
        }
        return NEW_SHIP
    }

    /** DS:4fdf: the usual drive of the ship that was bought last. */
    internal var driveThere by state.data.u16(0x4FDF)

    companion object {
        // What a fitting is.
        private const val BIT = 0
        private const val CABIN = 2
        private const val GUN = 4
        private const val DRIVE = 6
        private const val SHIELD = 8
        private const val MISSILE = 10

        // The tables, and the words of a hull and of a ship.
        private const val CAPSULE = 0x12
        private const val ROWS = 0x371
        private const val SIZE = 12
        const val MANY = 45
        private const val DRIVE_WORTH = 0x6E9
        private const val DRIVE_TONNES = 0x725
        private const val PART_NAMES = 0x743
        /** So many are in the table. */
        const val NAMED_PARTS = 18
        private const val PART_PRICES = 0x745
        private const val PRICE = 0x0A
        private const val NAME = 0x0E
        private const val USUAL_DRIVE = 0x14
        private const val BUILT_IN = 0x8000
        private const val MAY_SCOOP = 0x100
        private const val SCOOP = 0x14
        private const val CARGO_SCOOP = 0x1D
        private const val ONE_SHIELD = 0x40
        private const val MOST_PYLONS = 8
        private const val MOUNTINGS = 0xA7
        private const val GUNS = 0xA8
        private const val PYLONS = 0xAC
        private const val FITTED = 0x9E
        private const val SHIELDS = 0xB4
        private const val PUSHES = 0x92
        internal const val SHIPS = 0x1A0
        private const val A_TONNE = 0x20000000
        private const val NEW = 500
        const val PLATE = 0x4A0D
        const val PLATE_NAME = 0x0F
        private const val PUSH_NAMES = 0x9997

        const val PART = 0x9812
        const val HULL = 0x9813
        const val THRUSTER = 0x9814
        const val BOTH_SERVICES = 0x9815
        const val DRIVE_SERVICE = 0x9816
        const val EQUIPMENT_SERVICE = 0x9817
        const val REPAIRED = 0x98DA
        private const val BOTH_DONE = 0x98DB
        private const val SERVICE_DONE = 0x98DC
        private const val NEW_SHIP = 0x98D7

        private const val NO_MONEY = 0x99CD
        private const val NO_ROOM = 0x98E7
        private const val HAS_IT = 0x98E0
        private const val NO_PYLON = 0x98E1
        private const val HAS_DRIVE = 0x98E2
        private const val NOT_THERE = 0x98E3
        private const val DRIVE_BUILT_IN = 0x98E4
        private const val CABINS_IN_USE = 0x98E5
        const val MOUNTING_TAKEN = 0x98E6
        const val NO_MOUNTING = 0x98E8
        private const val FITTING = 0x98E9
        private const val REMOVING = 0x98EA
        private const val NO_SCOOP = 0x98EC
        private const val NEEDS_SCOOP = 0x98ED
        private const val TOO_MANY_MACHINES = 0x99BF
    }
}
