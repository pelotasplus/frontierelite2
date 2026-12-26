package dev.pelotasplus.frontier.rules.ships

import dev.pelotasplus.frontier.audio.Effect
import dev.pelotasplus.frontier.draw.view.plus
import dev.pelotasplus.frontier.galaxy.SpaceObject
import dev.pelotasplus.frontier.numbers.s16
import dev.pelotasplus.frontier.rules.*
import dev.pelotasplus.frontier.rules.flight.Contact
import dev.pelotasplus.frontier.rules.flight.Courses
import dev.pelotasplus.frontier.rules.flight.Laws

/** Missiles and mines, what stops them, and the energy bomb. */
class Missiles(
    private val state: State, private val laws: Laws, private val courses: Courses, private val contact: Contact, private val upkeep: Upkeep,
    private val loose: Loose, private val endings: Endings, private val damage: Damage,
) {
    private val force = state.program["el2m11"]

    // --------------------------------------------------------------- launching

    /** main:2211, slot 0034, at the thing in the slot [at]. Without room among the things it stays on its [pylon]. */
    fun launch(ship: SpaceObject, pylon: Int, at: Int): Boolean {
        val place = PYLONS + pylon - 1
        val code = ship.u8(place)
        if (code == 0) return false
        val one = state.add(0x4B, ship, 2 * (code and 7) + DUMMY) ?: return false
        ship.put8(place, 0)
        if (ship === state.ship) {
            if (!state.notes.hasFired) {
                state.notes.hasFired = true
                state.offences(DISCHARGE, null)
            }
            state.hold.room++
        } else ship.room++
        one.mover = ANOTHERS
        one.owner = NOBODYS
        val isMine = code and A_MINE != 0
        one.order = if (!isMine) Order.MISSILE else if (one.model == DUMMY) Order.DRIFTING else Order.MINE
        if (!isMine) one.put16(PUSH, FULL_PUSH)
        ((if (isMine) "Mine" else "Missile").encodeToByteArray() + 0).copyInto(one.bytes, NAME)
        one.goal = at
        one.put16(AIM_AHEAD, 8)
        if (!isMine) flees(state.things[at], one)
        state.sounds.near(Effect.LEAVES, ship.u8(Damage.FAR))
        one.goalInTheEnd = ship.number
        one.thoughts = 0
        beside(ship, one, pylon)
        return true
    }

    /** Its target: we are told, and another ship turns to shake it off. */
    private fun flees(target: SpaceObject, missile: SpaceObject) {
        if (state.isOurs(target.slot)) {
            state.say(INCOMING)
            return state.sounds.effect(Effect.WARNING)
        }
        if (target.mover != ANOTHERS || target.order >= Order.SHAKE_OFF) return
        target.order = Order.SHAKE_OFF
        target.goal = missile.number
    }

    /** It starts below the ship, from an even pylon to the left and from an odd one to the right. */
    private fun beside(ship: SpaceObject, missile: SpaceObject, pylon: Int) {
        val size = ship.u16(SIZE)
        val isLarge = size > LARGE
        val right = ship.column(RIGHT)
        val up = ship.column(UP)
        missile.putPlaces(PLACE, missile.place + LongArray(3) {
            val down = s16(up[it] * s16(-size) shl 1 shr 16)
            val side = s16(right[it] shr 2 shl if (isLarge) 1 else 0)
            s16(if (pylon and 1 != 0) down + side else down - side).toLong()
        })
    }

    // -------------------------------------------------------------- on its way

    /** el2m11:1e41, for missiles; a mine only waits. */
    internal fun think(missile: SpaceObject, units: Int) {
        missile.thoughts++
        if (missile.thoughts > LIFE) {
            blowUp(missile)
            return
        }
        upkeep.common(missile, units)
        val target = state.things[missile.goal]
        val course = courses.approach(missile, target, 3)
        if (course.exponent <= 4) return hits(missile, target)
        laws.limited(missile, intArrayOf(course.push[0], course.push[1], course.push[2] + FASTER))
        courses.turnTowards(missile)
    }

    /** A missile or a mine, each pass (el2m11:114f). */
    internal fun pass(thing: SpaceObject, step: Long) {
        val low = step.toInt()
        val isMissile = thing.order == Order.MISSILE
        if (isMissile) thing.restsLeft = 0
        laws.gravity(thing, low)
        if (isMissile) {
            laws.push(thing, low)
            laws.turn(thing, low, low)
        }
        laws.move(thing, step)
        if (thing.thoughts != 0 && thing.model > MINE) loose.smoke(thing, behind(thing))
        val touch = contact.touching(thing, isHard = true)
        if (touch.bits and Contact.HARD != 0) return hits(thing, touch.other ?: return)
        if (state.loop.isDisturbed && isStopped(thing.model)) blowUp(thing)
    }

    /** Where it was a moment ago; only the lower halves of the numbers are counted back. */
    private fun behind(thing: SpaceObject): LongArray {
        val speed = thing.speed
        return LongArray(3) { k -> thing.place[k].let { (it shr 32 shl 32) or (it.toInt() - speed[k]).toUInt().toLong() } }
    }

    private fun isStopped(model: Int) = model != NUCLEAR && model != NAVAL && model != DUMMY && (model != SMART || state.loop.isAllDisturbed)

    /** el2m11:11f5: not who fired it, in its first two thoughts. */
    private fun hits(thing: SpaceObject, other: SpaceObject) {
        if (other.number == thing.goalInTheEnd && s16(thing.thoughts) <= SPARES) return
        if (thing.model == NUCLEAR && isForAContract(thing, other)) return
        if (contact.hurts.hurt(other, force.u16(FORCE + thing.model - DUMMY), thing.goalInTheEnd)) blowUp(thing) else isSpent(thing)
    }

    /** el2m11:1244. */
    private fun blowUp(thing: SpaceObject) = damage.explosion(thing).also { isSpent(thing) }

    private fun isSpent(thing: SpaceObject) {
        state.sounds.near(Effect.GREAT_BURST, thing.u8(Damage.FAR))
        endings.vanish(thing)
    }

    /**
     * el2m11:12a7: the base that a contract wants bombed, by a hit on it or on what it stands on. ORIGINAL BUG, 1340: it should hurt us when
     * we are near, but asks for the distance of the new cloud before that is worked out, and so never does.
     */
    private fun isForAContract(missile: SpaceObject, other: SpaceObject): Boolean {
        val base = missile.goal
        val contracts = state.contracts
        val n = (0..<contracts.count).firstOrNull { contracts.wantsBombed(it, state.here.star, base) } ?: return false
        if (other.number != base && other.number != state.things[base].space) return false
        // Without room for the cloud the original goes on with what is no thing; here the missile is only gone.
        val cloud = blowUp(missile) ?: return true
        cloud.larger = 0x0A
        contracts.end(n, 0xFF)
        with(state.things[base]) {
            kind = RUIN
            larger = 6
            flag = 8
        }
        return true
    }

    // --------------------------------------------------- against missiles, and all

    /** main:13fd, slot 001c. It works until the next picture is begun, for all missiles however far away they are. */
    fun disturb(ship: SpaceObject) {
        val isStrong = ship.fitted ushr NAVAL_ECM and 1 != 0
        if (!isStrong && ship.fitted ushr ECM and 1 == 0) return
        state.loop.isDisturbed = true
        if (isStrong) state.loop.isAllDisturbed = true
        ship.shinesFor = 2
        ship.shows = ship.shows and SHOWS_BOMB.inv() or SHOWS_ECM
        state.sounds.near(if (isStrong) Effect.NAVAL_ECM else Effect.ECM, ship.u8(Damage.FAR))
    }

    /** main:1468, slot 0020: once, and for every ship that is near enough. */
    fun bomb(ship: SpaceObject) {
        if (ship.fitted ushr BOMB and 1 == 0) return
        ship.fitted = ship.fitted and (1 shl BOMB).inv()
        if (ship.owner == Damage.PLAYERS) state.hold.room += BOMB_WEIGHT else ship.room += BOMB_WEIGHT
        ship.shinesFor = 7
        ship.shows = ship.shows and SHOWS_ECM.inv() or SHOWS_BOMB
        state.sounds.near(Effect.BOMB, ship.u8(Damage.FAR))
        for (other in state.things.reversed()) {
            if (other.flag == 0 || other.flag and State.PASSING != 0 || other.model > Damage.LAST_SHIP || other === ship) continue
            if (laws.distance(other, ship).second <= BOMB_REACH) contact.hurts.hurt(other, BOMB_FORCE, ship.number)
        }
        state.loop.isBombLit = true
    }

    private companion object {
        /** The models: a dummy and a proximity mine, and three of the four kinds of missiles. */
        const val DUMMY = 0x06
        const val MINE = 0x08
        const val SMART = 0x0C
        const val NAVAL = 0x0E
        const val NUCLEAR = 0x10
        const val RUIN = 0xCA

        const val FORCE = 0x394
        const val PYLONS = 0xAC
        const val PLACE = 0x2C
        const val NAME = 0xF6
        const val PUSH = 0x90
        const val AIM_AHEAD = 0xDA
        const val SIZE = 0x110
        const val LARGE = 0x4650
        /** A bit of what hangs on a pylon. */
        const val A_MINE = 0x40
        const val NOBODYS = 0xFD
        const val FULL_PUSH = 0x442
        const val FASTER = 0x1108
        const val LIFE = 60
        const val SPARES = 2
        const val INCOMING = 0x98AD
        const val DISCHARGE = 3

        const val ECM = 0x13
        const val NAVAL_ECM = 0x17
        const val BOMB = 0x1A
        const val SHOWS_ECM = 0x20
        const val SHOWS_BOMB = 0x40
        const val BOMB_WEIGHT = 4
        const val BOMB_REACH = 0x11
        const val BOMB_FORCE = 0x105
    }
}
