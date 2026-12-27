package dev.pelotasplus.frontier.draw.view

import dev.pelotasplus.frontier.data.Fields
import dev.pelotasplus.frontier.data.I32
import dev.pelotasplus.frontier.draw.Colours
import dev.pelotasplus.frontier.draw.paint.DrawList
import dev.pelotasplus.frontier.galaxy.SpaceObject
import dev.pelotasplus.frontier.numbers.Dice
import kotlin.reflect.KProperty

/** Where the pilot looks to (DS:2077). */
object Look {
    const val AHEAD = 0
    const val REAR = 1
    const val LEFT = 2
    const val RIGHT = 3
    const val OUTSIDE = 4
}

private const val NOWHERE = 0x8000

/** It has no place on the screen. */
internal fun SpaceObject.hide() {
    put16(0x6E, NOWHERE)
    put16(0x70, NOWHERE)
}

/**
 * All that the 3D view is drawn from: the [things] in 115 slots, and names over the original's data segment, [data], which
 * the rules of the game share: whatever is written there under one name is seen under all.
 */
class World(val data: ByteArray, val things: Array<SpaceObject>, val colours: Colours) {
    init {
        require(data.size >= SIZE) { "The data segment is too short." }
    }

    /** An empty one with [dice] of its own, and what the original sets before anything is drawn. */
    constructor(things: Array<SpaceObject>, colours: Colours, dice: Dice) : this(ByteArray(SIZE), things, colours) {
        this.dice.a = dice.a
        this.dice.b = dice.b
        begin()
    }

    val fields = Fields(data)

    /** A thing in the view makes a sound: which effect, and how loud. */
    var heard: (effect: Int, loudness: Int) -> Unit = { _, _ -> }

    /** DS:1fd9. */
    val dice = Dice(data, 0x1FD9)
    /** DS:2075: what goes on, in steps of 4: flying, landed, docked, a jump, or one of the scenes on the way into a station. */
    var state by fields.u8(0x2075)
    /** DS:2077, one of [Look]. */
    var look by fields.u8(0x2077)
    /** DS:2053: the slot of the player's ship. */
    var ship by fields.u8(0x2053)
    /** DS:1fc1: the fraction of the day, in 2 to the power -32. */
    var clock by fields.i32(0x1FC1)
    /** DS:1fc5. */
    var day by fields.i32(0x1FC5)
    /** DS:1fcf: the number of the pass: things keep places and turns that were found for it. */
    var stamp by fields.u8(0x1FCF)
    /** DS:200b, bit 1: the things of a view were drawn since the start or a load. */
    var wereThingsDrawn by fields.bit(0x200B, 1)
    /** DS:1fd1: pictures on surfaces, how fine planets are, how many rings of air are left out. */
    var detail by fields.array(0x1FD1, 3)
    /** DS:1fd7: below 0 no sky is drawn. */
    var haze by fields.u16(0x1FD7)
    /** DS:1fe1: the way of the light, for things among the stars. */
    var light by fields.array(0x1FE1, 3)
    /** DS:1fe7: the same for things in a space that turns, when the eye is in it. */
    var lightInside by fields.array(0x1FE7, 3)
    /** DS:1fed: light that does not come from a sun, for [lightDue] passes (DS:1ff3). */
    var fixedLight by fields.array(0x1FED, 3)
    var lightDue by fields.u16(0x1FF3)
    private val lightSteps = fields.words(0x1FF5, 8)
    /** DS:1ff5: eight steps of light, without sign. */
    var shades: IntArray
        get() = IntArray(8) { lightSteps[it] and 0xFFFF }
        set(value) = lightSteps.set(value)
    /** DS:1f87: where the list of things to draw begins. */
    var listTop by fields.u16(0x1F87)
    /** DS:209f, 20a1 and 20a5: from where the outside view looks. */
    var outsideAcross by fields.u16(0x209F)
    var outsideUp by fields.u16(0x20A1)
    /** DS:20a3: how far away, below 0. The view uses the upper half. */
    var outsideAway by fields.i32(0x20A3)
    var outsideDistance: Int
        get() = outsideAway ushr 16
        set(value) { outsideAway = (value shl 16) or (outsideAway and 0xFFFF) }
    /** DS:462f: whether that turns with the ship. */
    var outsideTurns by fields.flag(0x462F)
    /** DS:2127 and 2129: how the turret is turned. */
    var turretAcross by fields.u16(0x2127)
    var turretUp by fields.u16(0x2129)
    /** DS:2087: what is left of a scene or a jump. */
    var stageLeft by fields.i32(0x2087)
    /** DS:56e7: how far the clock went for this pass, and its upper half, DS:56e9. */
    var step by fields.i32(0x56E7)
    var stepGone: Int
        get() = step ushr 16
        set(value) { step = (value shl 16) or (step and 0xFFFF) }
    /** DS:539d: the whole of a jump. */
    var jumpWhole by fields.i32(0x539D)
    /** DS:462e. */
    var sky by fields.flag(0x462E)
    /** DS:2079: the slot of what is aimed at, and DS:2081: the entry of the colour that marks it. */
    var target by fields.u8(0x2079)
    var targetEntry by fields.u16(0x2081)
    /** DS:1fcd: 7fh when the whole screen is drawn anew, ffh when only the view is; the lowest bit is 0 where the last view stays under this one. */
    var drawn by fields.u8(0x1FCD)
    var keepsView: Boolean
        get() = drawn and 1 == 0
        set(value) { drawn = if (value) drawn and 0xFE else drawn or 1 }
    /** DS:207d: the pad in the station. */
    var pad by fields.u8(0x207D)
    private var airBytes by fields.i32(0x892E)
    /** DS:892e: the colour behind everything, three parts of six bits in a byte each. */
    var air: Int
        get() = airBytes.let { (it and 0xFF shl 16) or (it and 0xFF00) or (it shr 16 and 0xFF) }
        set(value) { airBytes = (airBytes and 0xFF000000.toInt()) or (value and 0xFF shl 16) or (value and 0xFF00) or (value shr 16 and 0xFF) }
    /** DS:205b: the station the ship is at. */
    var station by pointer(0x205B)
    /** DS:1fce: whether the logo stands under the opening already; in a flight, whether the panel is drawn. */
    var titled by fields.flag(0x1FCE)
    /** DS:56dd: the side a ray met last. */
    var lastSide by fields.array(0x56DD, 3)

    /** DS:56a7 and 56a1: the direction of the side a ray was stopped by, along the axes of the space it began in and along those of the stars. */
    var ownSide by fields.array(0x56A7, 3)
    var outerSide by fields.array(0x56A1, 3)

    val self: SpaceObject get() = things[ship]

    /** How many rows of the window stand for the 200 of the original; null when nobody wants the sharp picture. No rule sees it. */
    var rows: Int? = null

    /** A list for one picture of this world; [stack] is where that of the original stands. */
    fun newList(stack: Int = 0x10000) = DrawList(listTop, stack).also { it.hasForms = rows != null }

    /** Who is where a far pointer in the data segment points. */
    fun pointer(at: Int) = Pointer(fields.i32(at))

    inner class Pointer internal constructor(private val place: I32) {
        operator fun getValue(of: Any?, name: KProperty<*>): SpaceObject? {
            val value = place.getValue(of, name)
            if (value ushr 16 != SEGMENT) return null
            val start = (value and 0xFFFF) - FIRST
            return when {
                start == 0 -> things[0]
                start >= AFTER_FIRST && (start - AFTER_FIRST) % SpaceObject.SIZE == 0 -> things.getOrNull((start - AFTER_FIRST) / SpaceObject.SIZE + 1)
                else -> null
            }
        }

        operator fun setValue(of: Any?, name: KProperty<*>, value: SpaceObject?) = place.setValue(of, name, if (value == null) 0 else pointerTo(value.slot))
    }

    /** What is there before the first picture. */
    internal fun begin() {
        state = 0x14
        stamp = 1
        detail = intArrayOf(1, 2, 0)
        air = 0x030317
        drawn = 0xFF
    }

    companion object {
        /** What of the original's data segment is kept: all that is its own, and the first of the next, which it uses too. */
        const val SIZE = 0x9000
        private const val SEGMENT = 0x2AC1
        internal const val DATA = 0x1792
        private const val FIRST = 4 + 0x74
        private const val AFTER_FIRST = 0x60

        /** The far pointer to the thing in a slot. */
        fun pointerTo(slot: Int) = (SEGMENT shl 16) or (FIRST + if (slot == 0) 0 else AFTER_FIRST + SpaceObject.SIZE * (slot - 1))
    }
}
