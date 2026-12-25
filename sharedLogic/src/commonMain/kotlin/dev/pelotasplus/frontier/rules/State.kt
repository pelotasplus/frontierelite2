package dev.pelotasplus.frontier.rules

import dev.pelotasplus.frontier.data.Program
import dev.pelotasplus.frontier.draw.Colours
import dev.pelotasplus.frontier.draw.model.ModelTable
import dev.pelotasplus.frontier.draw.model.Shapes
import dev.pelotasplus.frontier.draw.view.World
import dev.pelotasplus.frontier.galaxy.SpaceObject
import dev.pelotasplus.frontier.galaxy.takeModel
import dev.pelotasplus.frontier.numbers.Numbers

/** A text of the game with its values: a message, or with [isBelow] a line under the page that is open. */
class Said(val text: Int, val isBelow: Boolean, val values: Map<Int, Any>)

/** What the rules know of the game besides the [world]: the flags and slots of the things, and what is said to the player. */
class State(val program: Program, val world: World) {
    val data get() = world.fields
    val things get() = world.things
    val dice get() = world.dice
    val ship: SpaceObject get() = world.self

    /** A snapshot has a flag for one thing more than there are. */
    private var lastFlag: Byte = 0

    /** What was said and not yet shown. */
    val said = ArrayDeque<Said>()

    /** Slot 0048: who hears that something happened. */
    var events: (Int, SpaceObject) -> Unit = { _, _ -> }

    val numbers = Numbers(program)
    val shapes = Shapes(program)
    val time = TimeWords(this)
    val hold = Hold(data)
    val here = Here(data)
    val law = Law(data)
    val notes = Notes(data)
    val ports = PortList(world.data)
    val contracts = Contracts(world.data)

    /** DS:2057: the ship that is ours; while it is made anew that is not yet [ship]. */
    var ourShip by world.pointer(0x2057)

    /** Entry 7 of module 15: something the police may note, and the station that speaks of it. UNTIL STEP 6: nobody does. */
    var offences: (Int, SpaceObject?) -> Unit = { _, _ -> }

    /** The time as one number: days, and 32 bits of a day. */
    var now: Long
        get() = (world.day.toLong() shl 32) or world.clock.toUInt().toLong()
        set(value) {
            world.clock = value.toInt()
            world.day = (value shr 32).toInt()
        }

    /** The bytes of [PARTS], in this order: flags, things and four pieces of the data segment. */
    fun load(snapshot: ByteArray) {
        require(snapshot.size == SNAPSHOT) { "A snapshot has $SNAPSHOT bytes, not ${snapshot.size}" }
        for (thing in things) thing.flag = snapshot[thing.slot].toInt() and 0xFF
        lastFlag = snapshot[things.size]
        var at = FLAGS
        for (thing in things) {
            val size = sizeOf(thing)
            snapshot.copyInto(thing.bytes, 0, at, at + size)
            at += size
        }
        for ((from, size) in PARTS) {
            snapshot.copyInto(world.data, from, at, at + size)
            at += size
        }
    }

    fun snapshot(): ByteArray {
        val out = ByteArray(SNAPSHOT)
        for (thing in things) out[thing.slot] = thing.flag.toByte()
        out[things.size] = lastFlag
        var at = FLAGS
        for (thing in things) {
            thing.bytes.copyInto(out, at, 0, sizeOf(thing))
            at += sizeOf(thing)
        }
        for ((from, size) in PARTS) {
            world.data.copyInto(out, at, from, from + size)
            at += size
        }
        return out
    }

    private fun sizeOf(thing: SpaceObject) = if (thing.slot == 0) FIRST else SpaceObject.SIZE

    /** A word of what a model flies by. */
    internal fun flightWord(model: Int, at: Int): Int = shapes[ModelTable.GAME, model].let { it.image.u16(it.address + it.headWord(FLIGHT) + at) }

    internal fun mass(model: Int) = flightWord(model, 6)

    // ------------------------------------------------------------------ slots

    /** The highest slot that nobody has. */
    fun free(lowest: Int = 1): Int? = (things.size - 1 downTo lowest).firstOrNull { things[it].flag == 0 }

    /** main:089c: it is gone, and nobody is told. */
    fun remove(thing: SpaceObject) {
        if (thing.flag and PASSING != 0) time.passing--
        thing.flag = 0
    }

    /** main:09e9: a copy of [like] in the highest free slot, else in that of one which may be dropped; null when there is no room. */
    fun add(flag: Int, like: SpaceObject, model: Int = 0, lowest: Int = 1): SpaceObject? {
        val free = free(lowest)
        val slot = free ?: (things.size - 1 downTo 1).firstOrNull { things[it].flag and PASSING != 0 } ?: return null
        if (slot < lowest) return null
        if (free == null) time.passing--
        val thing = things[slot]
        thing.flag = flag
        if (flag and PASSING != 0) time.passing++
        if (like !== thing) like.bytes.copyInto(thing.bytes)
        if (model != 0) fill(thing, model)
        thing.put8(NUMBER, slot)
        return thing
    }

    /** What lies one byte before the first thing: the original takes that for a thing when there is no room. */
    fun beforeFirst(): SpaceObject {
        val pool = ByteArray(1 + FIRST + SpaceObject.SIZE)
        pool[0] = lastFlag
        things[0].bytes.copyInto(pool, 1, 0, FIRST)
        things[1].bytes.copyInto(pool, 1 + FIRST)
        return SpaceObject(pool.copyOf(SpaceObject.SIZE), 0, 0)
    }

    /** main:0a82: what a model brings along. */
    fun fill(thing: SpaceObject, model: Int) {
        thing.put32(0x7E, world.clock)
        thing.put32(0x82, world.day)
        takeModel(program, thing, model)
    }

    // --------------------------------------------------------------- messages

    /** Entry 7 of module 12: a message to the player. It ends the fast time, except in hyperspace; a few of them do not. */
    fun say(text: Int, isSlowing: Boolean = true, values: Map<Int, Any> = emptyMap()) {
        if (isSlowing && world.state != Doing.JUMPING) normalSpeed()
        said.addLast(Said(text, false, values))
    }

    /** el2m10:0b4f: time goes at its normal pace again. */
    fun normalSpeed() = time.normal()

    companion object {
        const val SNAPSHOT = 50_360
        private const val FLAGS = 0x74
        private const val FIRST = 0x60
        const val PASSING = 0x20
        private const val NUMBER = 0x5D
        private const val FLIGHT = 0x1C
        
        /** From, and how many bytes, in the data segment. */
        private val PARTS = listOf(0x380 to 0x400, 0x1F78 to 0x1008, 0x4600 to 0x1600, 0x8700 to 0x400, 0x2F80 to 0x1680)

        /** A state in which nothing has happened: the data segment is as the file has it. */
        fun of(program: Program, colours: Colours = Colours()): State {
            val data = program["data"].data + program["loader_data"].data
            return State(program, World(data.copyOf(World.SIZE), Array(115) { SpaceObject(ByteArray(SpaceObject.SIZE), it, 0) }, colours))
        }
    }
}
