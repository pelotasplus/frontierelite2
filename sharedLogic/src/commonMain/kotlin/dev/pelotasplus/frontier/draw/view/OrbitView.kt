package dev.pelotasplus.frontier.draw.view

import dev.pelotasplus.frontier.draw.paint.DrawList
import dev.pelotasplus.frontier.galaxy.Leftovers
import dev.pelotasplus.frontier.galaxy.SpaceObject

/** What stands for a thing that is no body on the map of the orbits: a [model], and what tells it its size. */
internal class Sign(val model: Int, val size: Int)

/** The bodies of the [world] of the map as the camera [eye] sees them, and with [hasOrbits] the way of each and a [sign] for all else (el2m05:0687). */
internal fun Views.orbits(world: World, eye: SpaceObject, leftovers: Leftovers, hasOrbits: Boolean, sign: (SpaceObject) -> Sign): DrawList {
    val pass = ViewPass(tools, world, leftovers)
    world.lights(eye, tools.numbers, tools.main)
    for (thing in world.things.reversed()) {
        if (thing.flag and 8 == 0) continue
        val rest = thing.u8(0x61)
        if (rest != 0) {
            thing.put8(0x61, rest - 1)
            continue
        }
        thing.put16(0x72, pass.hour)
        pass.draw(thing, eye, Room.FOR_BODY)
    }
    if (hasOrbits) for (thing in world.things.reversed()) {
        if (thing.flag == 0 || thing.flag and 0x20 != 0) continue
        if (thing.u8(0x5E) == BODY) pass.orbit(world, thing, eye) else pass.sign(thing, eye, sign(thing))
    }
    return pass.list
}

/** el2m05:0850: the way of a body about the one it belongs to. */
private fun ViewPass.orbit(world: World, thing: SpaceObject, eye: SpaceObject) {
    if (thing.parent == 0 || thing.u8(0x118) and 0x20 != 0) return
    val around = world.things[thing.parent]
    val ring = SpaceObject(ByteArray(SpaceObject.SIZE), 0, 0)
    val size = thing.u16(0x88) - 0x19
    ring.put16(0x86, thing.u16(0x86))
    ring.put16(0x88, size)
    ring.put16(0x58, size)
    ring.put8(0x44, around.parent)
    ring.put16(0x5A, ORBIT)
    ring.putPlaces(0x2C, around.place)
    ring.put16s(0, tools.numbers.spun(thing.u16(0x9C), thing.u16(0x96)))
    draw(ring, eye, Room.FOR_ORBIT)
}

/** el2m05:092a: for a moment the thing has another model. */
private fun ViewPass.sign(thing: SpaceObject, eye: SpaceObject, sign: Sign) {
    val model = thing.model
    val kept = thing.u16(0x74)
    thing.put16(0x5A, sign.model)
    thing.put16(0x74, sign.size)
    draw(thing, eye, Room.FOR_SIGN)
    thing.put16(0x5A, model)
    thing.put16(0x74, kept)
}

private const val BODY = 1
private const val ORBIT = 0xB2
