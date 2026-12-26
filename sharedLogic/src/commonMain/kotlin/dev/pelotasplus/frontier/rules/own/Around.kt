package dev.pelotasplus.frontier.rules.own

import dev.pelotasplus.frontier.audio.Effect
import dev.pelotasplus.frontier.draw.view.Ray
import dev.pelotasplus.frontier.draw.view.plus
import dev.pelotasplus.frontier.draw.view.unit
import dev.pelotasplus.frontier.galaxy.SpaceObject
import dev.pelotasplus.frontier.numbers.s16
import dev.pelotasplus.frontier.rules.*
import dev.pelotasplus.frontier.rules.flight.Contact
import dev.pelotasplus.frontier.rules.flight.Laws
import dev.pelotasplus.frontier.rules.flight.Touch
import dev.pelotasplus.frontier.rules.ships.Berths
import dev.pelotasplus.frontier.rules.ships.Loose
import dev.pelotasplus.frontier.texts.Values

/** What is around our ship: ground and air, fuel to scoop and heat, and what one sees going by. */
class Around(
    private val state: State, private val laws: Laws, private val contact: Contact, private val ray: Ray, private val loose: Loose,
) {
    private val world = state.world
    private val cockpit = state.cockpit
    private val dice = state.dice
    private val tables = state.program["el2m03"]

    /** el2m03:1849: what the ship touches; fuel from a gas planet or a sun, and heat. */
    fun look(ship: SpaceObject): Touch {
        val touch = contact.touching(ship, isHard = true)
        cockpit.height = touch.distance
        cockpit.touched = touch.bits
        if (touch.distance.toUInt() < JUMP_HEIGHT) state.notes.isHigh = false
        else if (world.state != Doing.GONE) state.notes.isHigh = true
        val other = touch.other
        if (touch.bits and Contact.SPACE != 0) {
            if (other != null) scoop(ship, other)
        } else if (ship.fitted ushr LIFE_SUPPORT and 1 == 0) {
            // Without air what lives on board dies, a tonne of each in every pass.
            for ((alive, dead) in listOf(Hold.SLAVES to Hold.FERTILIZER, Hold.ANIMALS to Hold.MEAT)) if (state.hold.goods[alive] != 0) {
                state.hold.add(alive, -1)
                state.hold.add(dead, 1)
            }
        }
        return touch
    }

    /** ORIGINAL BUG: heat past the limit hurts the star, not the ship. */
    private fun scoop(ship: SpaceObject, other: SpaceObject) {
        if (other.model !in GIVES_FUEL) return
        if (ship.fitted ushr SCOOP and 1 != 0) {
            if (cockpit.height.toUInt() > SCOOP_HEIGHT || cockpit.speed < SCOOP_SPEED) return
            val left = cockpit.scoopIn.toUInt().toLong() - world.step.toUInt().toLong()
            cockpit.scoopIn = left.toInt()
            if (left >= 0) return
            if (state.hold.used < state.hold.room) {
                state.hold.used++
                state.hold.add(Hold.HYDROGEN, 1)
                state.say(SCOOPED, values = Values(a = state.hold.goods[Hold.HYDROGEN] and 0xFFFF))
                state.events(A_TONNE_CAME, ship)
                state.sounds.effect(Effect.LOADED)
            }
        }
        if (other.model >= A_SUN) {
            val heat = cockpit.heat + (world.step ushr (if (other.model < A_HOT_SUN) 10 else 8) and 0xFFFF)
            cockpit.heat = heat
            if (heat > 0xFFFF) contact.hurts.hurt(other, 0xFFFF, 0)
        }
        cockpit.scoopIn = SCOOPS_FOR
    }

    fun pass(ship: SpaceObject, touch: Touch) = if (touch.bits and Contact.SPACE != 0) nearGround(ship) else inSpace(ship)

    /** el2m03:1129: air, or ground: a part of the speed for each unit of time. */
    private fun brake(ship: SpaceObject) {
        val step = minOf(world.step.toUInt(), 0x7FFFu).toInt()
        ship.speed = ship.speed.map { it - (s16(it shr 10) * step shr 9) }.toIntArray()
    }

    /** el2m03:10ad: in air, or on the ground. */
    fun nearGround(ship: SpaceObject) {
        if (!isLow) return
        val speed = cockpit.speed
        if (ship.fitted ushr AIR_SHIELD and 1 == 0) {
            val heat = cockpit.heat + (speed ushr 4 and 0xFFFF)
            cockpit.heat = heat
            if (heat > 0xFFFF || speed ushr 10 != 0) contact.hurts.hurt(ship, if (heat > 0xFFFF) 0xFFFF else speed ushr 10 and 0xFFFF, 0)
        }
        if (state.preferences.hasWind && state.preferences.hasEffects && state.wordOf(ship.space, SKY) <= MOST_SKY) {
            state.loop.isWindy = true
            state.sounds.effect(Effect.WIND)
        }
        if (cockpit.speed >= BRAKED_FROM) {
            brake(ship)
            if (!isLow) return
        }
        tuft(ship)
    }

    private val isLow get() = cockpit.height.toUInt() <= NEAR_GROUND

    /** el2m03:11a2: no air. */
    fun overGround(ship: SpaceObject) {
        state.loop.isWindy = false
        if (isLow) tuft(ship)
    }

    /** el2m03:19fe: nothing near: dust to see how fast it goes. */
    private fun inSpace(ship: SpaceObject) {
        if (cockpit.height.toUInt() < NEAR_GROUND) return overGround(ship)
        state.loop.isWindy = false
        stone(ship)
        if (!state.preferences.hasDust || !cockpit.isOpen) return
        if (dice.raw() and 0xFFFF > OFTEN || state.time.pace == 0) return
        val dust = state.add(0x2A, ship, DUST) ?: return
        dust.age = 0
        dust.turning = 0
        dust.mover = ANOTHERS
        dust.order = Order.DUST
        loose.spin(dust)
        dust.larger = (dice.raw() and 3) + state.time.paceShift - 7 + cockpit.speedShift
        ahead(dust, ship.speed, 0x19)
        dust.put8(0x2C, 0)
    }

    /** Puts a thing where the ship will be in a while; the time grows with the pace of the clock. */
    private fun ahead(thing: SpaceObject, speed: IntArray, less: Int) {
        val shift = less - state.time.paceShift
        thing.putPlaces(0x2C, thing.place + LongArray(3) { speed[it].toLong() shl 32 shr shift })
    }

    /** el2m03:1c3b: among the stones of the middle of a system. */
    private fun stone(ship: SpaceObject) {
        if (dice.raw() and 0xFFFF > SELDOM || ship.space != MIDDLE || loose.stones >= loose.mostStones) return
        val stone = state.add(0x0F, ship, STONE) ?: return
        loose.stones++
        stone.age = 0
        stone.turning = 0
        stone.mover = ANOTHERS
        stone.order = Order.STONE
        stone.owner = NOBODYS
        val a = dice.raw()
        stone.seed = a.rotateLeft(16)
        val b = dice.raw()
        ahead(stone, sum(ship.speed, intArrayOf(s16(b) shr 1, s16(dice.second), s16(a) shr 1)), 0x15)
        stone.speed = IntArray(3)
    }

    /** el2m03:11b5: something small to see on the ground ahead, so that one sees how fast it goes. */
    private fun tuft(ship: SpaceObject) {
        if (state.time.passing >= MOST_PASSING || !state.preferences.hasDust || !cockpit.isOpen) return
        if (dice.raw() and 0xFFFF > OFTEN) return
        val z = dice.raw()
        val x = dice.raw()
        val way = state.numbers.unit(intArrayOf(s16(x), s16(dice.second), s16(z)))
        val down = ship.column(UP)
        val start = ship.speed.let { speed -> IntArray(3) { (speed[it] shl 8) + (down[it] shl 10) } }
        val hit = ray.cast(ship, way, 0x3FFFFFFuL, ship.slot, SEEN_SIDE, start) ?: return
        if (hit.distance.toInt() == 0 || hit.slot != ship.space) return
        val ground = state.things[hit.slot].model
        if (ground !in FIRST_GROUND..LAST_GROUND) return
        val place = hit.place ?: return
        val entry = TUFTS + 0x20 * kindOn(ground) + 4 * (dice.raw() ushr 2 and 7)
        val tuft = state.add(0x2A, ship, tables.u16(entry)) ?: return
        tuft.larger = tables.u16(entry + 2)
        tuft.mover = ANOTHERS
        tuft.order = Order.TUFT
        tuft.put16(0x7A, 0xFFFF)
        val a = dice.raw()
        tuft.seed = a.rotateLeft(16)
        loose.spin(tuft, a, dice.second)
        tuft.putColumn(AHEAD, world.ownSide)
        laws.square(tuft)
        tuft.swapUpAndAhead()
        val isInAir = cockpit.touched and Contact.SPACE != 0
        if (!(isInAir && dice.raw() < 0)) {
            val isTownNear = state.here.town != 0 && laws.distance(state.things[state.here.town], tuft).second <= 0x0E
            if (isTownNear && !isInAir) return state.remove(tuft)
            if (isTownNear) tuft.kind = PUFF_ON_GROUND
        } else tuft.kind = PUFF_ON_GROUND
        tuft.placedAt = 0
        tuft.putPlaces(0x2C, place)
    }

    /** Which row of eight models grows on this ground. */
    private fun kindOn(ground: Int) = when (ground) {
        in 0x7A..0x82 -> 0
        0x84, 0x86, 0x8C -> 3
        0x88, 0x8A, 0x8E, 0x90 -> 1
        else -> 2
    }

    internal companion object {
        /** What a ray is asked for: the place, and the side that it meets. */
        const val SEEN_SIDE = Ray.PLACE or Ray.NORMAL or Ray.SIDE
        const val NEAR_GROUND = 0x1312D00u
        const val JUMP_HEIGHT = 0xB71B00u
        private const val SCOOP_HEIGHT = 0x1C9C380u
        private const val SCOOP_SPEED = 0x2328
        private const val SCOOPS_FOR = 0x2468A
        private const val BRAKED_FROM = 0xBB8
        private const val LIFE_SUPPORT = 17
        private const val SCOOP = 20
        private const val AIR_SHIELD = 30
        private val GIVES_FUEL = 0x92..0xAE
        private const val A_SUN = 0x98
        private const val A_HOT_SUN = 0x9E
        private const val SKY = 0xB6
        private const val MOST_SKY = 0x116
        private const val OFTEN = 0x3332
        private const val SELDOM = 0x1999
        private const val MIDDLE = 0x72
        private const val STONE = 0x7C
        private const val DUST = 0x76
        private const val NOBODYS = 0xFC
        private const val MOST_PASSING = 0x0F
        private const val FIRST_GROUND = 0x7A
        private const val LAST_GROUND = 0x98
        private const val TUFTS = 0x7F4
        private const val PUFF_ON_GROUND = 0xC6
        private const val SCOOPED = 0x98EF
        private const val A_TONNE_CAME = 0x16
    }
}
