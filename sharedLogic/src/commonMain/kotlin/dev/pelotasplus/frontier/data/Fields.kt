package dev.pelotasplus.frontier.data

import kotlin.reflect.KProperty

/** Names over [bytes], the low byte of a number first: `var state by data.u8(0x2075)`. A place outside of them is refused when the name is made. */
class Fields(val bytes: ByteArray) {
    private fun checked(at: Int, size: Int): Int {
        require(at >= 0 && size > 0 && at <= bytes.size - size) { "No $size bytes at ${at.toString(16)}h" }
        return at
    }

    fun u8(at: Int) = U8(bytes, checked(at, 1))
    fun s8(at: Int) = S8(bytes, checked(at, 1))
    fun u16(at: Int) = U16(bytes, checked(at, 2))
    fun s16(at: Int) = S16(bytes, checked(at, 2))
    fun i32(at: Int) = I32(bytes, checked(at, 4))
    fun i64(at: Int) = I64(bytes, checked(at, 8))

    /** One bit of a byte. */
    fun bit(at: Int, n: Int) = Bit(bytes, checked(at, 1), 1 shl n)

    /** A byte that is 0 for no; yes is written as ffh. */
    fun flag(at: Int) = Flag(bytes, checked(at, 1))

    /** [count] numbers of 16 bits with sign, in place. */
    fun words(at: Int, count: Int) = Words(bytes, checked(at, 2 * count), count)

    /** [count] numbers of 32 bits, in place. */
    fun longs(at: Int, count: Int) = Longs(bytes, checked(at, 4 * count), count)

    /** The same as one value: each reading is a copy. */
    fun array(at: Int, count: Int) = WordArray(words(at, count))
}

private fun ByteArray.byte(at: Int) = this[at].toInt() and 0xFF
private fun ByteArray.word(at: Int) = byte(at) or (byte(at + 1) shl 8)
private fun ByteArray.long(at: Int) = word(at) or (word(at + 2) shl 16)
private fun ByteArray.word(at: Int, value: Int) {
    this[at] = value.toByte()
    this[at + 1] = (value shr 8).toByte()
}

private fun ByteArray.long(at: Int, value: Int) {
    word(at, value)
    word(at + 2, value shr 16)
}

class U8 internal constructor(private val bytes: ByteArray, private val at: Int) {
    operator fun getValue(of: Any?, name: KProperty<*>): Int = bytes.byte(at)
    operator fun setValue(of: Any?, name: KProperty<*>, value: Int) { bytes[at] = value.toByte() }
}

class S8 internal constructor(private val bytes: ByteArray, private val at: Int) {
    operator fun getValue(of: Any?, name: KProperty<*>): Int = bytes[at].toInt()
    operator fun setValue(of: Any?, name: KProperty<*>, value: Int) { bytes[at] = value.toByte() }
}

class U16 internal constructor(private val bytes: ByteArray, private val at: Int) {
    operator fun getValue(of: Any?, name: KProperty<*>): Int = bytes.word(at)
    operator fun setValue(of: Any?, name: KProperty<*>, value: Int) = bytes.word(at, value)
}

class S16 internal constructor(private val bytes: ByteArray, private val at: Int) {
    operator fun getValue(of: Any?, name: KProperty<*>): Int = bytes.word(at).toShort().toInt()
    operator fun setValue(of: Any?, name: KProperty<*>, value: Int) = bytes.word(at, value)
}

class I32 internal constructor(private val bytes: ByteArray, private val at: Int) {
    operator fun getValue(of: Any?, name: KProperty<*>): Int = bytes.long(at)
    operator fun setValue(of: Any?, name: KProperty<*>, value: Int) = bytes.long(at, value)
}

class I64 internal constructor(private val bytes: ByteArray, private val at: Int) {
    operator fun getValue(of: Any?, name: KProperty<*>): Long = (bytes.long(at + 4).toLong() shl 32) or bytes.long(at).toUInt().toLong()
    operator fun setValue(of: Any?, name: KProperty<*>, value: Long) {
        bytes.long(at, value.toInt())
        bytes.long(at + 4, (value shr 32).toInt())
    }
}

class Bit internal constructor(private val bytes: ByteArray, private val at: Int, private val bit: Int) {
    operator fun getValue(of: Any?, name: KProperty<*>): Boolean = bytes.byte(at) and bit != 0
    operator fun setValue(of: Any?, name: KProperty<*>, value: Boolean) {
        bytes[at] = (if (value) bytes.byte(at) or bit else bytes.byte(at) and bit.inv()).toByte()
    }
}

class Flag internal constructor(private val bytes: ByteArray, private val at: Int) {
    operator fun getValue(of: Any?, name: KProperty<*>): Boolean = bytes[at] != 0.toByte()
    operator fun setValue(of: Any?, name: KProperty<*>, value: Boolean) { bytes[at] = if (value) -1 else 0 }
}

class Words internal constructor(private val bytes: ByteArray, private val at: Int, val size: Int) {
    private fun place(n: Int): Int {
        require(n in 0..<size) { "No word $n of $size" }
        return at + 2 * n
    }

    operator fun get(n: Int): Int = bytes.word(place(n)).toShort().toInt()
    operator fun set(n: Int, value: Int) = bytes.word(place(n), value)
    fun set(values: IntArray) { for (n in 0..<size) this[n] = values[n] }
    fun toArray() = IntArray(size) { this[it] }
    fun fill(value: Int) { for (n in 0..<size) this[n] = value }
}

class Longs internal constructor(private val bytes: ByteArray, private val at: Int, val size: Int) {
    private fun place(n: Int): Int {
        require(n in 0..<size) { "No number $n of $size" }
        return at + 4 * n
    }

    operator fun get(n: Int): Int = bytes.long(place(n))
    operator fun set(n: Int, value: Int) = bytes.long(place(n), value)
}

class WordArray internal constructor(private val words: Words) {
    operator fun getValue(of: Any?, name: KProperty<*>): IntArray = words.toArray()
    operator fun setValue(of: Any?, name: KProperty<*>, value: IntArray) = words.set(value)
}
