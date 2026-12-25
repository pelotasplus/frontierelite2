package dev.pelotasplus.frontier.draw.view

import dev.pelotasplus.frontier.draw.Colours
import dev.pelotasplus.frontier.galaxy.SpaceObject
import dev.pelotasplus.frontier.numbers.Dice

/** Where the pilot looks to (DS:2077). */
object Look {
    const val AHEAD = 0
    const val REAR = 1
    const val LEFT = 2
    const val RIGHT = 3
    const val OUTSIDE = 4
}

/** All that the 3D view is drawn from: the [things] in 115 slots, and what the original keeps in its data segment. */
class World(val things: Array<SpaceObject>, val colours: Colours, val dice: Dice) {
    /** DS:2075: what goes on, in steps of 4: flying, landed, docked, a jump, or one of the scenes on the way into a station. */
    var state = 0x14
    /** DS:2077, one of [Look]. */
    var look = Look.AHEAD
    /** DS:2053: the slot of the player's ship. */
    var ship = 0
    /** DS:1fc1: the fraction of the day, in 2 to the power -32. */
    var clock = 0
    /** DS:1fc5. */
    var day = 0
    /** DS:1fcf: the number of the pass: things keep places and turns that were found for it. */
    var stamp = 1
    /** DS:1fd1: pictures on surfaces, how fine planets are, how many rings of air are left out. */
    var detail = intArrayOf(1, 2, 0)
    /** DS:1fd7: below 0 no sky is drawn. */
    var haze = 0
    /** DS:1fe1: the way of the light, for things among the stars. */
    var light = IntArray(3)
    /** DS:1fe7: the same for things in a space that turns, when the eye is in it. */
    var lightInside = IntArray(3)
    /** DS:1fed: light that does not come from a sun, for [lightDue] passes (DS:1ff3). */
    var fixedLight = IntArray(3)
    var lightDue = 0
    /** DS:1ff5: eight steps of light. */
    var shades = IntArray(8)
    /** DS:1f87: where the list of things to draw begins. */
    var listTop = 0
    /** DS:209f, 20a1 and 20a5: from where the outside view looks. */
    var outsideAcross = 0
    var outsideUp = 0
    var outsideDistance = 0
    /** DS:462f: whether that turns with the ship. */
    var outsideTurns = false
    /** DS:2127 and 2129: how the turret is turned. */
    var turretAcross = 0
    var turretUp = 0
    /** DS:2087: what is left of a scene or a jump. */
    var stageLeft = 0
    /** DS:56e7: how far the clock went for this pass, and DS:56e9. */
    var step = 0
    var stepGone = 0
    /** DS:539d: the whole of a jump. */
    var jumpWhole = 0
    /** DS:462e. */
    var sky = false
    /** DS:2079: the slot of what is aimed at, and DS:2081: the entry of the colour that marks it. */
    var target = 0
    var targetEntry = 0
    /** DS:1fcd: whether the last view stays under this one. */
    var keepsView = false
    /** DS:207d: the pad in the station. */
    var pad = 0
    /** DS:892e: the colour behind everything, three parts of six bits in a byte each. */
    var air = 0x030317
    /** DS:205b: the station the ship is at. */
    var station: SpaceObject? = null
    /** DS:1fce: whether the logo stands under the opening already. */
    var titled = false
    /** DS:56dd: the side a ray met last. */
    var lastSide = IntArray(3)

    val self: SpaceObject get() = things[ship]
}
