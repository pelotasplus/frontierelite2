package dev.pelotasplus.frontier.measure

import dev.pelotasplus.frontier.data.Bytes
import dev.pelotasplus.frontier.draw.Colours
import dev.pelotasplus.frontier.draw.view.World
import dev.pelotasplus.frontier.galaxy.SpaceObject
import dev.pelotasplus.frontier.numbers.Dice

/** A recorded view of the original, written by tools/appcheck.py in the order of its FIELDS. Each [world] is a fresh one. */
class View(val name: String, private val data: Bytes, private val from: Int) {
    var end = from
        private set

    init {
        world()
    }

    fun world(): World {
        var at = from
        fun int() = data.i32(at).also { at += 4 }
        fun ints(count: Int) = IntArray(count) { int() }
        fun bytes(count: Int) = data.copy(at, count).also { at += count }
        val head = ints(5)
        val stamp = int()
        val detail = ints(3)
        val haze = int()
        val dice = Dice(int(), int())
        val world = World(Array(115) { SpaceObject(ByteArray(SpaceObject.SIZE), it, 0) }, Colours(), dice)
        world.state = head[0]
        world.look = head[1]
        world.ship = head[2]
        world.clock = head[3]
        world.day = head[4]
        world.stamp = stamp
        world.detail = detail
        world.haze = haze
        world.light = ints(3)
        world.lightInside = ints(3)
        world.fixedLight = ints(3)
        world.lightDue = int()
        world.shades = ints(8)
        world.listTop = int()
        ints(2)
        world.outsideAcross = int()
        world.outsideUp = int()
        world.outsideDistance = int()
        world.outsideTurns = int() != 0
        world.turretAcross = int()
        world.turretUp = int()
        world.stageLeft = int()
        world.step = int()
        world.stepGone = int()
        world.jumpWhole = int()
        world.sky = int() != 0
        world.target = int()
        world.keepsView = int() and 1 == 0
        world.pad = int()
        ints(3)
        val station = int()
        repeat(int()) {
            val slot = int()
            val flag = int()
            world.things[slot] = SpaceObject(bytes(SpaceObject.SIZE), slot, flag)
        }
        world.station = world.things[station]
        bytes(int())
        world.colours.load(bytes(int()))
        end = at
        return world
    }
}

fun readViews(data: Bytes): List<View> {
    var at = 4
    return List(data.i32(0)) {
        val name = data.untilZero(at)
        View(name.decodeToString(), data, at + name.size + 1).also { at = it.end }
    }
}
