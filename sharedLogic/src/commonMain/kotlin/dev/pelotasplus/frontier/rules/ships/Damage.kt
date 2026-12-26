package dev.pelotasplus.frontier.rules.ships

import dev.pelotasplus.frontier.audio.Effect
import dev.pelotasplus.frontier.draw.view.plus
import dev.pelotasplus.frontier.galaxy.SpaceObject
import dev.pelotasplus.frontier.numbers.s16
import dev.pelotasplus.frontier.rules.*
import dev.pelotasplus.frontier.rules.flight.Hurts
import dev.pelotasplus.frontier.texts.Values

/** What a hit does: shield, hull, what breaks, and what is left of a ship. */
class Damage(private val state: State, private val loose: Loose, private val endings: Endings) : Hurts {
    private val dice = state.dice
    private val main = state.program["main"]

    /** main:1952, slot 0010, for any ship: first the shield, then the hull. No: that was its end. */
    override fun hurt(thing: SpaceObject, force: Int, by: Int): Boolean {
        endings.shot(thing, by)
        fun sounds(effect: Int) = state.sounds.near(effect, thing.u8(FAR))
        if (thing.flag and NO_HARM != 0 || !state.isShip(thing.model)) {
            sounds(Effect.HULL)
            return true
        }
        val left = thing.shield - force
        thing.shield = maxOf(left, 0)
        if (left >= 0) {
            sounds(Effect.SHIELD)
            thing.shows = thing.shows or 1
        } else {
            val through = -left
            val hull = thing.hull - through
            thing.hull = hull
            if (hull <= 0) {
                destroy(thing, by)
                return false
            }
            thing.smokes = 0x0A
            sounds(Effect.HULL)
            val quarter = hull shr 2
            if (through >= quarter || (through shl 16 or force ushr 1) / quarter >= dice.raw() and 0xFFFF) somethingBreaks(thing)
        }
        if (thing.owner == PLAYERS) state.events(WE_ARE_HIT, thing)
        return true
    }

    // ------------------------------------------------------------- what breaks

    /** main:1ec4: one of the 19 things that are fitted. The number of its name, or null when there was none. */
    private fun breaks(ship: SpaceObject): Int? {
        val fitted = ship.fitted
        if (fitted == 0) return null
        repeat(FITTINGS) {
            val n = dice.below(FITTINGS)
            val bit = n xor 0x10
            if (fitted ushr bit and 1 != 0) {
                ship.broken = ship.broken or (1 shl bit)
                ship.fitted = fitted and (1 shl bit).inv()
                return main.u16(FITTED_NAMES + 2 * n).let { if (it == 0xFFFF) NO_NAME else it }
            }
        }
        return null
    }

    /** main:2540, slot 01cc: every 1a5e0h units something may break, the likelier the longer ago the ship was looked after. */
    fun breaks(ship: SpaceObject, units: Int) {
        val ours = state.cockpit
        val left = ours.wearIn.toUInt().toLong() - units
        ours.wearIn = left.toInt()
        if (left >= 0) return
        ours.wearIn = left.toInt() + 0x1A5E0
        ours.partsAge--
        ours.driveAge--
        if (dice.raw() and 0xFF > ours.partsAge) breaks(ship)?.let { return state.say(SOMETHING_BROKEN, values = Values(a = it)) }
        if (dice.raw() and 0xFF <= ours.driveAge || ship.drive == 0) return
        toScrap(state.driveMass(ship.drive))
        ship.drive = 0
        ship.tank = 0
        state.say(DRIVE_BROKEN)
    }

    private fun toScrap(tonnes: Int) = with(state.hold) {
        add(Hold.RUBBISH, tonnes)
        used += tonnes
        room += tonnes
    }

    /** The drive is gone, or only the interplanetary one is left; ours stays in the hold as scrap. */
    private fun driveBreaks(ship: SpaceObject, left: Int) {
        val was = ship.drive
        if (left != 0 && was == 0) return
        ship.drive = left
        if (left == 0) ship.tank = 0
        if (ship.owner == PLAYERS) toScrap(state.driveMass(was) - 4 * left)
    }

    /** main:1cac. */
    private fun somethingBreaks(ship: SpaceObject) {
        val isOurs = ship.owner == PLAYERS
        fun say(text: Int, name: Int? = null) { if (isOurs) state.say(text, values = Values(a = name)) }
        if (isOurs) {
            val place = dice.below(state.flightWord(ship.model, 8))
            if (place < state.hold.room) return cargoBreaks(place)
        }
        val chance = dice.raw() and 0xFFFF
        if (chance >= 0x5555) {
            breaks(ship)?.let { say(FITTED_LOST, it) }
        } else if (chance >= 0x1C71) {
            val n = dice.below(6)
            ship.put16(PUSHES + 2 * n, 0)
            if (isOurs) state.cockpit.pushes[n] = 0
            say(PUSH_LOST, PUSH_NAMES + n)
        } else {
            driveBreaks(ship, if (chance >= 0x888) 1 else 0)
            say(DRIVE_LOST)
        }
    }

    /** main:1dbe: the tonne at this [place] in the hold becomes rubbish. */
    private fun cargoBreaks(place: Int) {
        val hold = state.hold
        if (place >= hold.used) return
        var left = place
        for (kind in Hold.RUBBISH downTo 0) {
            left = left - hold.goods[kind] and 0xFFFF
            if (left and 0x8000 == 0) continue
            hold.add(kind, -1)
            hold.add(Hold.RUBBISH, 1)
            return state.say(CARGO_LOST, values = Values(a = GOODS + kind))
        }
    }

    // ------------------------------------------------------------- the end of a ship

    /** main:1aad: a reward, a cloud, cargo, and the ship is gone. */
    private fun destroy(ship: SpaceObject, by: Int) {
        if (by != 0 && state.isOurs(by)) reward(ship)
        state.sounds.near(Effect.BURST, ship.u8(FAR))
        if (explosion(ship) != null && ship.model in FIRST_SHIP..LAST_SHIP) {
            repeat(dice.below(6) - 1) { throwOut(ship, METAL) }
            val load = minOf(ship.room shr 1, 4)
            if (load != 0) repeat(dice.below(load) - 1) { throwOut(ship, main.u8(WRECK_CARGO + (dice.raw() and 0x1F))) }
        }
        endings.vanish(ship, by)
    }

    private fun reward(ship: SpaceObject) {
        val ours = state.ourShip ?: state.ship
        val career = state.career
        if (ship.owner == HUNTER && ship.bounty != 0 && ours.fitted ushr MAPPER and 1 != 0) {
            state.say(PAID, values = Values(c = ship.bounty), kind = Said.FEDERATION)
            career.money += 10 * (ship.bounty and 0xFFFF)
        }
        if (!state.isShip(ship.model)) return
        val score = career.score
        career.score = score + s16(state.flightWord(ship.model, 0x16))
        if (career.score ushr 16 != score ushr 16) state.say(HIGHER_RANK, values = Values(c = if (ship.owner == HUNTER) ship.bounty else 0), kind = Said.FEDERATION)
    }

    /**
     * The cloud in the place of a ship or a missile, if there is room. ORIGINAL BUG, main:1be2: the size was to go by the mass of the ship, but the model asked is that of the cloud itself, which
     * has no flight data; so all are as large as the ship was drawn,
     * and the great sound for a heavy one (main:1c0c) is never asked for.
     */
    internal fun explosion(ship: SpaceObject): SpaceObject? {
        val cloud = state.add(BURST_FLAGS, ship, CLOUD) ?: return null
        cloud.mover = ANOTHERS
        cloud.order = Order.BURST
        cloud.fading = -1
        cloud.door = 0xFFFF
        loose.spin(cloud)
        return cloud
    }

    /** main:1df3: a piece of cargo beside the ship, with its speed and a little more, if there is room. */
    internal fun throwOut(ship: SpaceObject, kind: Int): SpaceObject? {
        val piece = state.add(0x0F, ship, Loose.CARGO, lowest = FULL_ROOM) ?: return null
        piece.put16(0x74, kind)
        (state.texts.raw(GOODS + kind) + 0).copyInto(piece.bytes, NAME)
        piece.owner = NOBODYS
        piece.mover = ANOTHERS
        piece.order = Order.THROWN_OUT
        piece.burns = 6
        val across = dice.raw()
        val ahead = dice.raw()
        val more = intArrayOf(ahead shr 0x16, dice.second shr 0x16, across shr 0x16)
        piece.speed = sum(piece.speed, more)
        piece.putPlaces(0x2C, piece.place + LongArray(3) { more[it].toLong() })
        return piece
    }

    internal companion object {
        const val CLOUD = 0xBC
        const val PLAYERS = 0xFF
        const val FIRST_SHIP = 0x14
        const val LAST_SHIP = 0x4E
        private const val NO_HARM = 0x10
        const val FAR = 0x5F
        private const val WE_ARE_HIT = 0x17
        private const val FITTINGS = 19
        private const val MAPPER = 0x16
        private const val HUNTER = 0xFB
        private const val NOBODYS = 0xFA
        private const val METAL = 0x0F
        private const val BURST_FLAGS = 9
        private const val FULL_ROOM = 0x14
        private const val WRECK_CARGO = 0x44
        private const val PUSHES = 0x92
        private const val NAME = 0xF6
        private const val FITTED_NAMES = 0x1E
        /** The text of nothing: the last of the 19 has no name, for the game never fits it. */
        private const val NO_NAME = 0x3000
        private const val PUSH_NAMES = 0x9997
        const val GOODS = 0x8E00
        private const val CARGO_LOST = 0x98B1
        private const val FITTED_LOST = 0x98B2
        private const val DRIVE_LOST = 0x98B3
        private const val PUSH_LOST = 0x98B4
        private const val DRIVE_BROKEN = 0x98B5
        private const val SOMETHING_BROKEN = 0x98B6
        private const val HIGHER_RANK = 0x98B8
        private const val PAID = 0x8635
    }
}
