package dev.pelotasplus.frontier.rules

import dev.pelotasplus.frontier.audio.Effect
import dev.pelotasplus.frontier.audio.Silent
import dev.pelotasplus.frontier.audio.Slots
import dev.pelotasplus.frontier.data.Program
import dev.pelotasplus.frontier.data.SaveFile
import dev.pelotasplus.frontier.draw.Colours
import dev.pelotasplus.frontier.draw.model.ModelTable
import dev.pelotasplus.frontier.draw.model.Shapes
import dev.pelotasplus.frontier.draw.view.World
import dev.pelotasplus.frontier.galaxy.SpaceObject
import dev.pelotasplus.frontier.galaxy.takeModel
import dev.pelotasplus.frontier.numbers.Numbers
import dev.pelotasplus.frontier.texts.Argument
import dev.pelotasplus.frontier.texts.Names
import dev.pelotasplus.frontier.texts.Texts
import dev.pelotasplus.frontier.texts.Values

/**
 * A text of the game with its values and who [sender] is: a message, or with [isBelow] a line under the page that is open. After our
 * end nobody hears it. The [kind] tells how it is shown: below 0 it is nobody's, bit 0 says that the text names who speaks.
 */
class Said(
    val text: Int, val isBelow: Boolean, val values: Values = Values(), val sender: ByteArray? = null, val isHeard: Boolean = true,
    val kind: Int = if (sender == null) NOBODY else SOMEBODY,
) {
    companion object {
        const val NOBODY = -1
        const val SOMEBODY = 0
        const val FEDERATION = 0x39
    }
}

/** What the rules know of the game besides the [world]: the flags and slots of the things, and what is said to the player. */
class State(val program: Program, val world: World) {
    val data get() = world.fields
    val things get() = world.things
    val dice get() = world.dice
    val ship: SpaceObject get() = world.self

    /** A snapshot has a flag for one thing more than there are. */
    private var lastFlag: Byte = 0

    /** What the original keeps behind the last thing, and what it leaves on its stack: the name of the chosen system and, from [STAR_LINE] on, a line about its star. Only its saved games need both. */
    val rest = ByteArray(0xBE)
    val stack = ByteArray(0x51)

    /** What was said and not yet shown. */
    val said = ArrayDeque<Said>()

    /** Slot 0048: who hears that something happened. */
    var events: (Int, SpaceObject) -> Unit = { _, _ -> }

    val numbers = Numbers(program)
    val shapes = Shapes(program)
    val time = TimeWords(this)
    val hold = Hold(data)
    val here = Here(data)
    val goal = Goal(data)
    val system = SystemWords(data)
    val travel = Travel(data)
    val law = Law(data)
    val notes = Notes(data)
    val ports = PortList(world.data)
    val contracts = Contracts(world.data)
    val cockpit = Cockpit(data)
    val preferences = Preferences(data)
    val loop = LoopFlags(data)
    val panel = PanelWords(data)
    val career = Career(data)
    val devices = Devices(data)
    val maps = MapWords(data)
    val orbitMap = OrbitWords(data)
    val desk = DeskWords(data)
    val status = StatusWords(data)
    val files = FileWords(data)
    val names by lazy { Names(program) }
    val texts by lazy { Texts(program, names) }

    /** The driver of the sound card. */
    var sounds: Slots = Silent

    /** DS:2057: the ship that is ours; while it is made anew that is not yet [ship]. */
    var ourShip by world.pointer(0x2057)

    /** DS:56f7: which list of things is meant, ours or that of the maps. */
    internal var listOfThings by data.i32(0x56F7)

    /** DS:516b: the station that noted an offence, and sends the police. */
    var policeStation by world.pointer(0x516B)

    /** Entry 7 of module 15: something the police may note, and the station that speaks of it. */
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

    /** All that a saved game has (el2m10:1a87). */
    fun toSave(): SaveFile {
        val snapshot = snapshot()
        return SaveFile(
            snapshot.copyOf(DATA_PARTS) + rest,
            ByteArray(4 * ROWS) { world.data[MODULES + 8 * (it / 4) + it % 4] },
            world.data.copyOfRange(EVENTS, EVENTS + 4 * ROWS),
            world.data.copyOfRange(FIRST_GLOBAL, LAST_GLOBAL),
            stack.copyOf(),
        )
    }

    /** The same, but of things that are gone nothing is left in it. */
    fun toCleanSave(): SaveFile = toSave().also { save ->
        var at = FLAGS
        for (thing in things) {
            val size = sizeOf(thing)
            if (thing.flag == 0) save.objects.fill(0, at, at + size)
            at += size
        }
    }

    /** el2m10:1b1a: over the game that runs. What is not in it stays. */
    fun take(save: SaveFile) {
        val snapshot = snapshot()
        save.objects.copyInto(snapshot, 0, 0, DATA_PARTS)
        load(snapshot)
        save.objects.copyInto(rest, 0, DATA_PARTS)
        for ((n, value) in save.modules.withIndex()) world.data[MODULES + 8 * (n / 4) + n % 4] = value
        save.events.copyInto(world.data, EVENTS)
        save.globals.copyInto(world.data, FIRST_GLOBAL)
        save.stack.copyInto(stack)
    }

    private fun sizeOf(thing: SpaceObject) = if (thing.slot == 0) FIRST else SpaceObject.SIZE

    /** A word of what a model flies by. */
    internal fun flightWord(model: Int, at: Int): Int = shapes[ModelTable.GAME, model].let { it.image.u16(it.address + it.headWord(FLIGHT) + at) }

    internal fun mass(model: Int) = flightWord(model, 6)

    /** The same for any number, as the original reads it: one that is no model leads anywhere in the segment. */
    internal fun massOfAny(number: Int): Int {
        val models = program["seg_42aa"]
        fun word(at: Int) = (at and 0xFFFF).let { if (it <= models.size - 2) models.u16(it) else 0 }
        val head = MODELS + word(MODELS + number)
        return word(head + word(head + FLIGHT) + 6)
    }

    /** Only a ship has numbers to fly by; nothing else can be hurt. */
    internal fun isShip(model: Int) = shapes.has(ModelTable.GAME, model) && shapes[ModelTable.GAME, model].headWord(FLIGHT) != 0

    /** main:0000: how heavy a drive is, in tonnes. */
    internal fun driveMass(drive: Int) = program["main"].u16(2 * drive)

    /** ORIGINAL BUG: thing 0 has a short record, and what is read past it is thing 1's. */
    internal fun wordOf(slot: Int, at: Int) = if (slot == 0 && at >= FIRST) things[1].u16(at - FIRST) else things[slot].u16(at)

    /** The last thing with this [name] that is no trifle. */
    internal fun named(name: ByteArray): SpaceObject? =
        things.firstOrNull { it.flag != 0 && it.flag and PASSING == 0 && nameOf(it).contentEquals(name) }

    /** Thing 0 has a short record, and its name is read out of the next. */
    private fun nameOf(thing: SpaceObject) = if (thing.slot == 0) things[1].data.untilZero(0xF6 - FIRST) else thing.name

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
    fun say(
        text: Int, isSlowing: Boolean = true, values: Values = Values(), sender: ByteArray? = null,
        kind: Int = if (sender == null) Said.NOBODY else Said.SOMEBODY,
    ) {
        if (isSlowing && world.state != Doing.JUMPING) normalSpeed()
        if (kind >= 0 && world.state != Doing.GONE) sounds.effect(Effect.MESSAGE)
        said.addLast(Said(text, false, values, sender, world.state != Doing.GONE, kind))
    }

    /** A number for a text; when it points to a name, that is the text. */
    internal fun argument(value: Int): Argument {
        val at = value and 0xFFFF
        val from = when (value ushr 16) {
            World.DATA -> world.data
            POOL -> things.firstOrNull { (World.pointerTo(it.slot) and 0xFFFF).let { start -> at >= start && at < start + sizeOf(it) } }
                ?.let { return Argument(value, it.bytes.untilZero(at - (World.pointerTo(it.slot) and 0xFFFF))) }
            else -> null
        }
        return Argument(value, from?.untilZero(at))
    }

    private fun ByteArray.untilZero(from: Int) = (from..<size).asSequence().map { this[it] }.takeWhile { it.toInt() != 0 }.toList().toByteArray()

    /** The same from a station or a ship: the third value is the seed of its looks. */
    internal fun sayFrom(who: SpaceObject, text: Int, isSlowing: Boolean = true, b: Int? = null, e: Int? = null) =
        say(text, isSlowing, Values(b = b, c = who.seed.rotateLeft(16), e = e?.let { Argument(it) }), who.name)

    /** el2m10:0b4f: time goes at its normal pace again. */
    fun normalSpeed() = time.normal()

    companion object {
        const val SNAPSHOT = 50_360
        private const val FLAGS = 0x74
        private const val POOL = 0x2AC1
        private const val FIRST = 0x60
        const val PASSING = 0x20
        private const val NUMBER = 0x5D
        internal const val FLIGHT = 0x1C
        private const val MODELS = 4

        /** Where in [stack] the line about the star begins. */
        const val STAR_LINE = 0x11
        /** Where in a snapshot the data segment begins. */
        private const val DATA_PARTS = 0x80EE - 0xBE
        /** DS:039a and 05d6: for each of 64 modules its state, every 8 bytes, and which events it hears. */
        private const val ROWS = 64
        private const val MODULES = 0x39A
        const val EVENTS = 0x5D6
        private const val FIRST_GLOBAL = 0x1FC1
        private const val LAST_GLOBAL = 0x55CB

        /** From, and how many bytes, in the data segment. */
        private val PARTS = listOf(0x380 to 0x400, 0x1F78 to 0x1008, 0x4600 to 0x1600, 0x8700 to 0x400, 0x2F80 to 0x1680)

        /** A state in which nothing has happened: the data segment is as the file has it. */
        fun of(program: Program, colours: Colours = Colours()): State {
            val data = program["data"].data + program["loader_data"].data
            return State(program, World(data.copyOf(World.SIZE), Array(115) { SpaceObject(ByteArray(SpaceObject.SIZE), it, 0) }, colours))
        }
    }
}
