package dev.pelotasplus.frontier.rules.ships

import dev.pelotasplus.frontier.audio.Effect
import dev.pelotasplus.frontier.draw.view.Ray
import dev.pelotasplus.frontier.galaxy.SpaceObject
import dev.pelotasplus.frontier.numbers.s16
import dev.pelotasplus.frontier.rules.*
import dev.pelotasplus.frontier.rules.flight.Contact

/** When a gun fires, how hard it hits in a step of time, and whom. */
class Guns(private val state: State, private val ray: Ray, private val contact: Contact, private val loose: Loose, private val upkeep: Upkeep, private val damage: Damage) {
    private val main = state.program["main"]

    /**
     * main:151d, slot 0030: [mounting] is 0 ahead, 1 astern, 2 and 3 for the turrets, and 4, from outside, as 0. The slot of what was
     * hit. ORIGINAL BUG, 15d9: a turret does not leave out its own ship, and the lower one of the Boa hits it with every shot.
     */
    fun fire(ship: SpaceObject, mounting: Int): Int? {
        val gun = ship.u8(GUNS + mounting)
        if (gun == 0) return null
        state.cockpit.lastGun = gun
        if (ship.reload != 0 || ship.heat > TOO_HOT || ship.tank == 0) return null
        if (state.isOurs(ship.number) && !state.notes.hasFired) {
            state.notes.hasFired = true
            state.offences(DISCHARGE, null)
        }
        ship.shows = ship.shows or FIRES
        val at = mount(ship, mounting)
        val nose = ship.column(AHEAD)
        val up = ship.column(UP)
        val from = IntArray(3) { nose[it] * at.along + up[it] * at.up shr 12 }
        ship.shotReached = 0xFFFF
        val hit = ray.cast(ship, at.way, REACH, at.spared, Ray.PLACE or Ray.NORMAL or Ray.SIDE, from)
        if (hit == null) {
            force(ship, gun)
            return null
        }
        ship.shotReached = (hit.distance shr 7).toInt()
        var target = state.things[hit.slot]
        val place = checkNotNull(hit.place)
        if (target.model == ASTEROID && gun == MINING) target = mine(ship, target, place)
        contact.hurts.hurt(target, force(ship, gun), ship.number)
        loose.smoke(ship, place, isSure = true)
        return hit.slot
    }

    /** Where a gun sits, before the middle and above it, where it looks, and what its shot goes through. */
    private class Mount(val along: Int, val up: Int, val way: IntArray, val spared: Int)

    private fun mount(ship: SpaceObject, mounting: Int): Mount {
        fun at(place: Int, way: IntArray, spared: Int) = Mount(s16(state.flightWord(ship.model, place)), s16(state.flightWord(ship.model, place + 2)), way, spared)
        val nose = ship.column(AHEAD)
        return when (mounting) {
            0, OUTSIDE -> {
                ship.shows = ship.shows or FIRES_AHEAD
                at(0x20, nose, ship.number)
            }
            1 -> {
                ship.shows = ship.shows or FIRES_ASTERN
                at(0x24, IntArray(3) { s16(-nose[it]) }, ship.number)
            }
            // The upper or the lower one, by where they look and not by which it is.
            else -> at(if (s16(state.world.turretUp) < 0) 0x28 else 0x2C, state.cockpit.turretWay, 0)
        }
    }

    /**
     * main:17ce: how hard [gun] hits in this step, in 16 bits; it reloads, the ship gets hot and burns fuel. ORIGINAL BUG: single shots
     * of a long step are counted with 16 bits, so many strong ones hit softly; and (1809) their heat has no limit and may begin anew at 0.
     */
    internal fun force(ship: SpaceObject, gun: Int): Int {
        val which = gun shr 3 and 15
        val step = state.world.step
        val power = main.u16(POWER + 2 * which)
        val total: Int
        state.sounds.near(if (which < FIRST_BURNING) Effect.SHOT else Effect.BEAM, ship.u8(FAR))
        if (which < FIRST_BURNING) {
            val reload = if (which == FIRST_BURNING - 1) LONG_RELOAD else RELOAD
            ship.heat += power shl 3
            ship.reload = reload
            val shots = when {
                step.toUInt() < reload.toUInt() -> 1
                step ushr 16 < reload -> (step.toUInt() / reload.toUInt()).toInt()
                else -> step and 0xFFFF
            }
            total = power * shots
        } else {
            total = minOf(power * (step ushr 7 and 0xFFFF).toUInt().toLong(), 0xFFFF).toInt()
            ship.heat = minOf(ship.heat + (total shl 3 shr main.u16(COOLING + 2 * (which - FIRST_BURNING)) and 0xFFFF), 0xFFFF)
        }
        upkeep.burn(ship, (total shl 4).toUInt().toLong())
        return total and 0xFFFF
    }

    /**
     * main:16c6: one to three pieces of ore, and the last of them, which is what the shot hits (ORIGINAL BUG, 171e: not the asteroid, which
     * so never loses anything). ORIGINAL BUG: only the first is of the kind that the asteroid tells, the next go by a word of the ship; and
     * without room for one its place is written one byte before thing 0, which is then taken for it.
     */
    internal fun mine(ship: SpaceObject, rock: SpaceObject, place: LongArray): SpaceObject {
        var last = rock
        repeat(state.dice.below(3) + 1) {
            val piece = damage.throwOut(ship, main.u8(ORE + (last.u8(0x76) and 7)))
            piece?.putPlaces(PLACE, place) ?: state.things[0].putPlaces(PLACE - 1, place)
            last = piece ?: state.beforeFirst()
        }
        return last
    }

    private companion object {
        const val GUNS = 0xA8
        const val OUTSIDE = 4
        const val FAR = 0x5F
        const val PLACE = 0x2C
        const val FIRES = 2
        const val FIRES_AHEAD = 4
        const val FIRES_ASTERN = 8
        const val TOO_HOT = 0xF000
        const val RELOAD = 0x795C
        const val LONG_RELOAD = 0xFFFF
        const val FIRST_BURNING = 4
        const val REACH = 0x7FFFFFuL
        const val ASTEROID = 0x7C
        const val MINING = 0x9A
        /** What the police call it. */
        const val DISCHARGE = 3
        const val ORE = 0x63
        const val COOLING = 0x71
        const val POWER = 0x7B
    }
}
