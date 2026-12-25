package dev.pelotasplus.frontier.draw.view

import dev.pelotasplus.frontier.data.Bytes
import dev.pelotasplus.frontier.data.Program
import dev.pelotasplus.frontier.draw.model.MIDDLE_X
import dev.pelotasplus.frontier.draw.model.MIDDLE_Y
import dev.pelotasplus.frontier.draw.model.ModelTable
import dev.pelotasplus.frontier.draw.model.Models
import dev.pelotasplus.frontier.draw.model.NEAREST
import dev.pelotasplus.frontier.draw.model.Projection
import dev.pelotasplus.frontier.draw.model.Seen
import dev.pelotasplus.frontier.draw.model.Shapes
import dev.pelotasplus.frontier.draw.model.Sight
import dev.pelotasplus.frontier.draw.model.Stand
import dev.pelotasplus.frontier.draw.model.What
import dev.pelotasplus.frontier.draw.paint.DrawList
import dev.pelotasplus.frontier.draw.paint.s16
import dev.pelotasplus.frontier.galaxy.Leftovers
import dev.pelotasplus.frontier.galaxy.SpaceObject
import dev.pelotasplus.frontier.numbers.Numbers

/** What a view needs of the player's files. */
internal class Tools(program: Program, val numbers: Numbers, val shapes: Shapes, val models: Models) {
    val main = program["main"]
    val modelData = program["seg_42aa"]
    val projection = Projection(program)
}

/**
 * Where the original's stack stands when it draws one thing: its list must end before. A list of things for a view of a
 * crowded place is longer than that, and then the last things are not drawn.
 */
internal object Room {
    const val OPEN = 0xF7DA
    const val WITH_HIT = 0xF7D4
    const val WITH_BLAST = 0xF6B4
    const val WITH_BEAM = 0xF6B0
    const val FOR_SKY = 0xF6C2
    const val FOR_STAGE = 0xF726
    const val BEFORE_HALL = 0xF724
    const val FOR_CLOUDS = 0xF72E
    const val FOR_BODY = 0xF83E
    const val FOR_SIGN = 0xF834
    const val FOR_ORBIT = 0xF71E
}

/** One view on its way: all of its things go into one list. */
internal class ViewPass(internal val tools: Tools, private val world: World, private val leftovers: Leftovers) {
    val list = DrawList(world.listTop, Room.OPEN)
    internal val hour = world.clock ushr 10 and 0xFFFF

    /** Slot 00ec: a model that stands ready before the camera. */
    fun ready(record: SpaceObject, room: Int) {
        if (!tools.shapes.has(ModelTable.GAME, record.model)) return
        list.stack = room
        tools.models.putReady(list, world.colours, tools.shapes[ModelTable.GAME, record.model], Bytes(record.bytes), Sight(NO_AXES, world.light, world.shades),
            world.dice, world.day, world.detail, leftovers)
    }

    /** main:b2e8: the stars behind everything. */
    fun sky(eye: SpaceObject) {
        val record = SpaceObject(ByteArray(SpaceObject.SIZE), 0, 0)
        record.put16s(0, if (eye.turns) world.turned(eye) else eye.axes)
        record.put32(0x1C, 0x200)
        record.put16(0x5A, SKY)
        ready(record, Room.FOR_SKY)
    }

    /** main:3810: whether it moved the camera's record, and whether a model in it did. */
    internal class Moved(val looked: Boolean, val inner: Boolean)

    internal fun draw(thing: SpaceObject, eye: SpaceObject, room: Int = Room.OPEN): Moved {
        if (!tools.shapes.has(ModelTable.GAME, thing.model)) return Moved(looked = false, inner = false)
        list.stack = room
        val shape = tools.shapes[ModelTable.GAME, thing.model]
        val (x, y, z) = world.near(thing, eye)
        var axes = eye.axes
        var ready: IntArray? = null
        val near = eye.parent == thing.u8(0x5D)
        if (eye.turns && !thing.turns) {
            if (near) ready = axes else axes = eye.s16s(0x46, 9)
        }
        val sight = Sight(axes, if (eye.turns) world.lightInside else world.light, world.shades)
        val stand = Stand(x, y, z, Bytes(thing.bytes), ready) { if (thing.turns && !eye.turns) world.turned(thing) else thing.axes }
        val seen = tools.models.put(list, world.colours, shape, stand, sight, world.dice, world.day, world.detail, leftovers)
        note(thing, seen, seen.shift - s16(shape.headWord(0x10)))
        return Moved(seen.what == What.MODEL && eye.turns && !thing.turns && !near, seen.innerModel)
    }

    /** What the thing keeps of it: the exponent of its distance, by how much it is too far to be seen, and its place on the screen. */
    private fun note(thing: SpaceObject, seen: Seen, tooFar: Int) {
        thing.put8(0x5F, seen.shift)
        thing.put8(0x60, 0)
        hide(thing)
        if (tooFar >= 0) {
            val size = (1 shl tooFar) and 0xFF
            thing.put8(0x60, if (size in 1..0x7F) size else 0x7F)
        } else if (seen.inside && seen.place[2] >= NEAREST) {
            tools.projection.of(seen.place[0], seen.place[1], seen.place[2])
            thing.put16(0x6E, tools.projection.x + MIDDLE_X)
            thing.put16(0x70, MIDDLE_Y - tools.projection.y)
        }
    }

    private fun hide(thing: SpaceObject) {
        thing.put16(0x6E, NOWHERE)
        thing.put16(0x70, NOWHERE)
    }

    /** Slot 00dc, main:127c. */
    fun things(eye: Eye) {
        world.lights(eye.thing, tools.numbers, tools.main)
        for (thing in world.things.reversed()) {
            if (thing.flag and 8 == 0 || thing.u8(0x61) != 0) continue
            thing.put16(0x72, hour)
            val seen = thing.u8(0x11D)
            if (seen != 0 && thing.u8(0x11B) != 0) blast(thing, eye.thing)
            thing.put8(0x11D, thing.u8(0x11D) and 3.inv())
            if (seen and 2 != 0) beam(thing, eye.thing)
            if (seen and 1 != 0) {
                val own = thing.model
                thing.put16(0x58, if (tools.shapes.has(ModelTable.GAME, own)) tools.shapes[ModelTable.GAME, own].head.fine else 0)
                thing.put16(0x5A, HIT)
                draw(thing, eye.thing, Room.WITH_HIT)
                thing.put16(0x58, 0)
                thing.put16(0x5A, own)
            } else if (thing.u8(0x5D) != eye.hidden) draw(thing, eye.thing) else hide(thing)
        }
    }

    /**
     * ORIGINAL BUG, main:7c56: a model inside a model puts its own segment over that of the camera at DS:07ea; main:3b66
     * moves the offset. Both are put back only after both clouds, so the second is seen from another place.
     */
    private fun lost(eye: SpaceObject, moved: Moved): SpaceObject {
        val at = if (moved.looked) 0x46 else 0
        val out = when {
            moved.inner -> tools.modelData.copy(EYE + at, CAMERA)
            !moved.looked -> return eye
            else -> {
                val words = intArrayOf(AFTER[world.state] ?: 0x2296, 0xFB1, 0x4C1, 0x17D, 3, 0x2D8)
                val stack = ByteArray(at + CAMERA)
                eye.bytes.copyInto(stack, 0, 0, CAMERA)
                for ((i, w) in words.withIndex()) {
                    stack[CAMERA + 2 * i] = w.toByte()
                    stack[CAMERA + 2 * i + 1] = (w shr 8).toByte()
                }
                val rest = CAMERA + 2 * words.size
                leftovers.stack.copyInto(stack, rest, 0, minOf(leftovers.stack.size, stack.size - rest))
                stack.copyOfRange(at, at + CAMERA)
            }
        }
        return SpaceObject(out.copyOf(SpaceObject.SIZE), 0, 0)
    }

    /** main:12ce: a cloud, twice, each time another way round. */
    private fun blast(thing: SpaceObject, given: SpaceObject) {
        val cloud = thing.copy()
        cloud.put16(0x5A, BLAST)
        cloud.put8(0x74, cloud.u8(0x11D))
        var eye = given
        repeat(2) {
            // Slot 012c: two words of two different numbers.
            val up = (world.dice.b xor 0x1234567F).rotateRight(7) and 0xFFFF
            val across = world.dice.raw() and 0xFFFF
            cloud.put16s(0, tools.numbers.spun(across, up))
            eye = lost(eye, draw(cloud, eye, Room.WITH_BLAST))
        }
    }

    /** main:b383: a shot from the front, the rear or a turret; only the first of these. */
    private fun beam(thing: SpaceObject, eye: SpaceObject) {
        val beam = thing.copy()
        var axes = thing.axes
        val mounts = Mounts(tools.shapes, thing.model)
        val guns = thing.u8(0x11D)
        var at: Mount
        val power: Int
        if (guns and 4 != 0) {
            thing.put8(0x11D, guns and 4.inv())
            at = mounts[Mounts.FRONT_GUN]
            power = beam.u8(0xA8)
        } else if (guns and 8 != 0) {
            thing.put8(0x11D, guns and 8.inv())
            at = mounts[Mounts.REAR_GUN]
            at = Mount(s16(-at.ahead), at.up)
            axes = IntArray(9) { if (it % 3 == 2) s16(-axes[it]) else axes[it] }
            power = beam.u8(0xA9)
        } else {
            thing.put8(0x11D, guns and 16.inv())
            val lower = s16(world.turretUp) >= 0
            at = if (lower) mounts.lowerTurret() else mounts[Mounts.UPPER_TURRET]
            power = beam.u8(if (lower) 0xAB else 0xAA)
        }
        val by = offset(axes, at.ahead, at.up)
        if (guns and 12 == 0) axes = tools.numbers.run { spin(spin(axes, 2, 0, world.turretAcross), 1, 2, world.turretUp) }
        beam.put16s(0, axes)
        beam.put16(0x7A, hour and 0xFF00 or power)
        beam.put16(0x5A, BEAM)
        beam.move(by)
        draw(beam, eye, Room.WITH_BEAM)
    }

    private companion object {
        const val SKY = 0x180
        const val BLAST = 0xC8
        const val BEAM = 0xBE
        const val HIT = 0xC0
        const val NOWHERE = 0x8000
        /** Where the camera's record lies on the stack. */
        const val EYE = 0xF998
        val NO_AXES = IntArray(9)
        /** Where each state goes on after its camera: a word that stands behind the camera's record. */
        val AFTER = mapOf(0x5C to 0x2284, 0x60 to 0x2284, 0x64 to 0x2284, 0x68 to 0x2284, 0x6C to 0x2F77, 0x70 to 0x2F95, 0x58 to 0x3AB0)
    }
}
