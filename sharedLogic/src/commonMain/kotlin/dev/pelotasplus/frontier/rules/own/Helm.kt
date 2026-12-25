package dev.pelotasplus.frontier.rules.own

import dev.pelotasplus.frontier.draw.view.Look
import dev.pelotasplus.frontier.draw.view.spin
import dev.pelotasplus.frontier.galaxy.SpaceObject
import dev.pelotasplus.frontier.numbers.s16
import dev.pelotasplus.frontier.rules.*
import dev.pelotasplus.frontier.rules.flight.Contact

/** The speed that is set, and how far to turn, by keys and pointer. */
class Helm(private val state: State) {
    private val world = state.world
    private val cockpit = state.cockpit

    /** el2m03:4112: how much the speed set changes: with itself, and with how long the key is held. */
    private fun paced(): Int {
        val size = cockpit.speedSet.toLong() shl 5
        var value = if (size == size.toInt().toLong()) (size.toInt() ushr 16) + 1 else 0x7FFF
        if (s16(cockpit.heldFor) > 0x10) value = minOf(value * cockpit.heldFor ushr 4, 0x7FFF)
        return value * (state.time.plainStep and 0xFFFF) ushr 6
    }

    private fun speedKeys() {
        if (cockpit.isHeld(Cockpit.FASTER)) {
            if (cockpit.speedSet < 0) {
                cockpit.speedSet = 0
                return
            }
            cockpit.speedSet = minOf(cockpit.speedSet.toLong() + paced(), Int.MAX_VALUE.toLong()).toInt()
        }
        if (!cockpit.isHeld(Cockpit.SLOWER)) {
            cockpit.isSlowing = false
            return
        }
        if (cockpit.speedSet > 0) {
            cockpit.isSlowing = true
            cockpit.speedSet = maxOf(cockpit.speedSet - paced(), 0)
        } else if (!cockpit.isSlowing) {
            cockpit.speedSet = maxOf(cockpit.speedSet.toLong() - (state.time.plainStep ushr 8), Int.MIN_VALUE.toLong()).toInt()
        }
    }

    /** el2m03:0d22: ahead, behind, the turrets that the ship has, outside. */
    fun nextView() {
        world.look = when (world.look) {
            Look.AHEAD -> Look.REAR
            Look.REAR -> if (state.ship.u8(MOUNTINGS) <= 2) Look.OUTSIDE else if (s16(world.turretUp) < 0) Look.LEFT else Look.RIGHT
            Look.LEFT, Look.RIGHT -> Look.OUTSIDE
            else -> Look.AHEAD
        }
    }

    /** el2m03:1e52. */
    fun read(ship: SpaceObject) {
        if (!cockpit.isOpen) return
        if (!cockpit.isEngineOff) speedKeys()
        steer(ship)
    }

    /** On a course that is not ours to steer only a turret turns. */
    fun turretOnly(ship: SpaceObject) { if (isTurret) steer(ship) }

    private val isTurret get() = world.look == Look.LEFT || world.look == Look.RIGHT

    /** el2m03:1ed6. */
    private fun steer(ship: SpaceObject) {
        val now = cockpit.pointer
        val before = cockpit.pointerBefore
        cockpit.pointerBefore = now
        val pace = minOf(state.time.plainStep.toUInt(), 0x7FFFu).toInt()
        val isFlat = state.preferences.isTurningFlat
        val (across, along) = cockpit.axes
        var side = s16(s16(now[0] - before[0] shl 6) - ((s16(-across) shr if (isFlat) 1 else 2) * pace shr 15))
        var up = s16(s16(before[1] - now[1] shl 6) + ((along shr 2) * pace shr 15))
        if (isTurret) return turnTurret(ship, side, up)
        if (!state.preferences.isSideReversed) side = s16(-side)
        if (state.preferences.isUpReversed) up = s16(-up)
        ship.put16(UP_LEFT, ship.u16(UP_LEFT) + up)
        if (isFlat && cockpit.touched and Contact.IN_DOCK == 0) {
            ship.put16(ROLL_LEFT, ship.u16(ROLL_LEFT) + side)
            if (cockpit.height.toUInt() > LOW) return
        }
        ship.put16(SIDE_LEFT, ship.u16(SIDE_LEFT) - side)
    }

    /** Below and above it goes over into the other turret, if the ship has two. */
    private fun turnTurret(ship: SpaceObject, side: Int, up: Int) {
        world.turretAcross += side
        val height = s16(world.turretUp - up)
        if (height < 0) {
            world.look = Look.LEFT
            world.turretUp = maxOf(height, -0x3FFF)
        } else if (ship.u8(MOUNTINGS) < 4) world.turretUp = -1
        else {
            world.look = Look.RIGHT
            world.turretUp = minOf(height, 0x3FFF)
        }
    }

    /** el2m03:2463 and 24d9: the way that a turret looks and shoots, found while the picture is prepared. */
    fun turretLooks() {
        if (!isTurret) return
        val once = state.numbers.spin(state.ship.axes, 2, 0, world.turretAcross)
        val axes = state.numbers.spin(once, 1, 2, world.turretUp)
        cockpit.turretWay = intArrayOf(axes[2], axes[5], axes[8])
    }

    internal companion object {
        /** So near the ground the ship rolls level by itself. */
        const val LOW = 0x2625A00u
        private const val UP_LEFT = 0x86
        const val ROLL_LEFT = 0x88
        private const val SIDE_LEFT = 0x8A
        private const val MOUNTINGS = 0xA7
    }
}
