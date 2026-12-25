package dev.pelotasplus.frontier.draw.view

import dev.pelotasplus.frontier.draw.model.ModelTable
import dev.pelotasplus.frontier.draw.model.Shape
import dev.pelotasplus.frontier.draw.model.Shapes
import dev.pelotasplus.frontier.draw.paint.s16
import dev.pelotasplus.frontier.galaxy.SpaceObject
import dev.pelotasplus.frontier.numbers.Numbers

/** A place on a ship: how far [ahead] and how far [up], in the ship's own measure. */
internal class Mount(val ahead: Int, val up: Int)

/** Front window, rear window, front gun, rear gun, and the two turrets. */
internal class Mounts(shapes: Shapes, model: Int) {
    private val shape: Shape? = if (shapes.has(ModelTable.GAME, model)) shapes[ModelTable.GAME, model] else null
    private val at = shape?.head?.flight

    operator fun get(n: Int): Mount {
        if (shape == null || at == null) return Mount(0, 0)
        val from = shape.address + at + 0x18 + 4 * n
        return Mount(shape.image.s16(from), shape.image.s16(from + 2))
    }

    /**
     * ORIGINAL BUG, main:b4d4: the lower turret's place is read relative to the height of the upper one, no longer to the
     * model: any two words of the segment.
     */
    fun lowerTurret(): Mount {
        if (shape == null || at == null) return Mount(0, 0)
        val from = this[4].up + at + 0x2C and 0xFFFF
        return if (from > shape.image.size - 4) Mount(0, 0) else Mount(shape.image.s16(from), shape.image.s16(from + 2))
    }

    companion object {
        const val FRONT_WINDOW = 0
        const val REAR_WINDOW = 1
        const val FRONT_GUN = 2
        const val REAR_GUN = 3
        const val UPPER_TURRET = 4
        const val LOWER_TURRET = 5
    }
}

/** The camera, in the form of a thing, and the slot of the ship that is left out, or 0. */
internal class Eye(val thing: SpaceObject, val hidden: Int)

/** Where the camera is on the axes of a ship. */
internal fun offset(axes: IntArray, ahead: Int, up: Int) = LongArray(3) { k -> (axes[3 * k + 2] * ahead + axes[3 * k + 1] * up shr 12).toLong() }

internal fun SpaceObject.move(by: LongArray) {
    x += by[0]
    y += by[1]
    z += by[2]
}

/** el2m03:2297. */
internal fun World.camera(numbers: Numbers, shapes: Shapes): Eye {
    val ship = self
    val eye = SpaceObject(ship.bytes.copyOf(CAMERA).copyOf(SpaceObject.SIZE), 0, 0)
    eye.put8(0x5C, 0)
    var axes = ship.axes
    if (look == Look.OUTSIDE) {
        axes = if (outsideTurns) numbers.spin(numbers.spin(axes, 2, 0, outsideAcross), 1, 2, outsideUp) else numbers.spun(outsideAcross, outsideUp)
        eye.put16s(0, axes)
        eye.move(LongArray(3) { (axes[3 * it + 2] * s16(outsideDistance) shr 7).toLong() })
        return Eye(eye, 0)
    }
    val mounts = Mounts(shapes, ship.model)
    var hidden = 0
    var at: Mount
    when (look) {
        Look.LEFT, Look.RIGHT -> {
            at = mounts[if (look == Look.LEFT) Mounts.UPPER_TURRET else Mounts.LOWER_TURRET]
            at = Mount(at.ahead, s16(at.up + if (look == Look.LEFT) 0x3E else -0x3E))
        }
        Look.REAR -> {
            axes = IntArray(9) { if (it % 3 != 1) s16(-axes[it]) else axes[it] }
            at = mounts[Mounts.REAR_WINDOW]
        }
        else -> {
            if (ship.turns) turned(ship)
            hidden = this.ship
            at = mounts[Mounts.FRONT_WINDOW]
        }
    }
    val by = offset(axes, at.ahead, at.up)
    if (look == Look.LEFT || look == Look.RIGHT) axes = numbers.spin(numbers.spin(axes, 2, 0, turretAcross), 1, 2, turretUp)
    eye.put16s(0, axes)
    eye.move(by)
    return Eye(eye, hidden)
}

/** How much of the ship's record the camera takes over. */
internal const val CAMERA = 0x60
