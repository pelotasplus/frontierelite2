package dev.pelotasplus.frontier.audio

import dev.pelotasplus.frontier.data.Bytes
import kotlin.reflect.KProperty

/** What went to the ports, in its order. */
class Writes {
    private var all = IntArray(64)
    var size = 0
        private set

    fun port(i: Int) = all[i] ushr 8
    fun value(i: Int) = all[i] and 0xFF

    fun add(port: Int, value: Int) {
        if (size == all.size) all = all.copyOf(2 * size)
        all[size++] = port shl 8 or (value and 0xFF)
    }

    fun clear() { size = 0 }
}

/**
 * The 64K of a driver, laid out as the original has them: some of its programs read, and tune 4 even plays, the driver's own
 * variables. An address never leaves them.
 */
internal class Memory(image: Bytes) {
    val bytes = image.data.copyOf(SIZE)

    fun u8(at: Int) = bytes[at and MOST].toInt() and 0xFF
    fun u16(at: Int) = u8(at) or (u8(at + 1) shl 8)
    fun put8(at: Int, value: Int) { bytes[at and MOST] = value.toByte() }
    fun put16(at: Int, value: Int) {
        put8(at, value)
        put8(at + 1, value shr 8)
    }

    fun byte(at: Int) = Byte8(this, at)
    fun word(at: Int) = Word16(this, at)

    companion object {
        const val SIZE = 0x10000
        const val MOST = 0xFFFF
    }
}

internal class Byte8(private val memory: Memory, private val at: Int) {
    operator fun getValue(of: Any?, name: KProperty<*>) = memory.u8(at)
    operator fun setValue(of: Any?, name: KProperty<*>, value: Int) = memory.put8(at, value)
}

internal class Word16(private val memory: Memory, private val at: Int) {
    operator fun getValue(of: Any?, name: KProperty<*>) = memory.u16(at)
    operator fun setValue(of: Any?, name: KProperty<*>, value: Int) = memory.put16(at, value)
}

/** A driver of the original. What it writes to the ports goes into the [Writes] that it is given. */
abstract class Driver internal constructor(image: Bytes, protected val game: Switchboard) : Slots {
    internal val memory = Memory(image)

    /** 0334: the program starts. */
    abstract fun start(into: Writes)

    /** 033c: the program ends. */
    abstract fun close(into: Writes)

    /** 034c: 1,193,182 / 5,899 times a second. */
    abstract fun tick(into: Writes)

    /** Whether it is heard, by the driver's own table at [table]. */
    protected fun isNear(distance: Int, table: Int) = distance and 0xFF < FAR && game.doesTimeRun && memory.u8(table + (distance and 0xFF)) != 0

    protected companion object {
        const val CLICK = 0x14
        const val FAR = 0x0F
        /** In the table of effects: there is none. */
        const val NONE = 0x80
    }
}

/**
 * The tune that starts when one is asked for, by its number, -1 or -2. One that is not allowed is changed for another by the
 * dice, and after 40 throws for the first that is. Null when all are off.
 */
internal fun nextTune(asked: Int, game: Switchboard): Int? {
    // ORIGINAL BUG: the dice give 0 to 6 and never 7, so the last tune comes only by its number or when all others are off.
    var n = if (asked >= 0) asked else game.below(if (asked and 1 != 0) 7 else 6)
    for (left in 39 downTo 0) {
        if (game.isAllowed(n)) return n
        if (left > 0) n = game.below(7)
    }
    return (0..7).firstOrNull(game::isAllowed)
}
