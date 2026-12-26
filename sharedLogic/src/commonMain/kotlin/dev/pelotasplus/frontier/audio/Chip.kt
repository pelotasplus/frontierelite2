package dev.pelotasplus.frontier.audio

/** How el2adlib speaks to the chip: notes, loudness and instruments of its channel [now]. */
internal class Chip(val memory: Memory) {
    /** The channel whose turn it is. */
    var now by memory.byte(0x565)
    var length by memory.byte(0x562)
    var drums by memory.byte(0x567)
    var operator by memory.byte(0x56F)
    private var dice by memory.word(0x56B)
    lateinit var into: Writes

    private val channels = HashMap<Int, Channel>()
    fun channel(n: Int): Channel = memory.u16(CHANNELS + 2 * (n and 0x7F)).let { at -> channels.getOrPut(at) { Channel(memory, at) } }
    fun operatorOf(n: Int) = memory.u8(OPERATORS + n)

    fun write(register: Int, value: Int) {
        into.add(ADDRESS, register)
        into.add(VALUE, value)
    }

    /** The driver's own dice, beside those of the game. */
    fun random(): Int {
        val v = dice + 0x9248 and 0xFFFF
        dice = v shr 3 or (v shl 13)
        return dice
    }

    /** el2adlib:0920. */
    fun silence() {
        dice = 0x1234
        write(1, 0x20)
        write(8, 0)
        write(0xBD, 0)
        for (n in 9 downTo 0) {
            if (n != STEERING) {
                write(operatorOf(n) + 0x40, 0x3F)
                write(operatorOf(n) + 0x43, 0x3F)
            }
            channel(n).clear()
        }
    }

    /** el2adlib:164e: what sounds there dies away at once. */
    fun letGo(n: Int) {
        if (isDrum(n)) return
        for (register in DYING) write(register + operatorOf(n), 0xFF)
        write(0xB0 + n, 0)
        write(0xB0 + n, 0x20)
    }

    private fun isDrum(n: Int) = drums != 0 && n.toByte() >= FIRST_DRUM

    /** el2adlib:1304: a note is octave * 16 + half-tone. */
    fun pitch(c: Channel, note: Int) {
        c.note = note
        tuneIn(c, c.bend != 0)
    }

    fun tuneIn(c: Channel, isBent: Boolean) {
        var high = (c.note and 0xF0) + c.octave and 0xFF
        var half = ((c.note and 15) + c.semitones).toByte().toInt()
        if (half >= 12) {
            half -= 12
            high += 0x10
        } else if (half < 0) {
            half += 12
            high -= 0x10
        }
        var value = memory.u16(NUMBERS + 2 * (half and 0x7F)) + c.detune and 0xFFFF
        value = ((high and 0xFF shr 2 and 0x1C or (value shr 8)) and 0xFF shl 8) or (value and 0xFF)
        if (isBent) value = bent(c, value) and 0xFFFF
        c.both = value or (c.block and KEY shl 8)
        sendPitch(c)
    }

    /** The number of a note moved towards the next or the last one by bend / 32. */
    private fun bent(c: Channel, value: Int): Int {
        val note = c.note and 15
        return if (c.bend < 0x80) value + memory.u8(memory.u16(BENDS + 2 * (note + 2)) + c.bend)
            else value - memory.u8(memory.u16(BENDS + 2 * note) + 0x100 - c.bend)
    }

    fun sendPitch(c: Channel) {
        write(0xA0 + now, c.number)
        write(0xB0 + now, c.block)
    }

    /** el2adlib:13cc: the key goes down, and the vibrato starts from its middle. */
    fun strike(c: Channel) {
        c.block = c.block or KEY
        write(0xB0 + now, c.block)
        c.swing = (c.both and 0x3FF ushr (9 - c.swingShift and 0x1F)) and 0xFF
        c.swingWait = c.swingDelay
    }

    /** el2adlib:1404: the key goes up. */
    fun release(c: Channel, left: Int = 0): Int {
        if (isDrum(now) || now == STEERING) return left
        c.block = c.block and KEY.inv()
        write(0xB0 + now, c.block)
        // ORIGINAL BUG: it spoils the count that its caller compares a second time.
        return c.block
    }

    /** el2adlib:1432: a length may grow by the dice; a note may end some eighths before it. */
    fun rest(c: Channel, length: Int) {
        this.length = length
        var whole = length
        if (c.byDice != 0) whole += random() and c.byDice else if (c.eighths != 0) c.offAt = (length shr 3) * c.eighths
        c.wait = whole
    }

    private fun quieter(value: Int, own: Int, soft: Int, c: Channel): Int {
        val less = if (soft != 0) (c.softness shl (soft + 1 and 0x1F) and 0xFFFF) shr 8 else 0
        val left = value - less and 0xFF
        return (if (left >= 0x80) 0 else minOf(left, QUIET)) or (own and 0xC0)
    }

    /** el2adlib:1514: of the second operator, which is the one that is heard. */
    fun level2(c: Channel) = quieter((c.level2 and QUIET) + c.more + c.loudness + c.extra, c.level2, c.soft2, c)

    /** el2adlib:1554: the first is heard itself only when the two are added. */
    fun level1(c: Channel) = quieter((c.level1 and QUIET) + if (c.adds != 0) c.more + c.loudness + c.extra else 0, c.level1, c.soft1, c)

    /** el2adlib:14da. */
    fun loud(c: Channel, n: Int) {
        write(operatorOf(n) + 0x43, level2(c))
        if (c.adds != 0) write(operatorOf(n) + 0x40, level1(c))
    }

    fun instrumentAt(n: Int) = memory.u16(INSTRUMENTS + 2 * n)

    /** el2adlib:15d3: eleven bytes. */
    fun instrument(c: Channel, at: Int, operator: Int) {
        fun of(i: Int) = memory.u8(at + i)
        write(0x20 + operator, of(0))
        write(0x23 + operator, of(1))
        write(0xC0 + now, of(2))
        c.adds = of(2) and 1
        write(0xE0 + operator, of(3))
        write(0xE3 + operator, of(4))
        c.level1 = of(5)
        write(0x40 + operator, level1(c))
        // ORIGINAL BUG: softness by note spoils the number of the operator for the registers after it.
        val second = if (c.soft1 != 0) c.soft1 + 1 else operator
        c.level2 = of(6)
        write(0x43 + second, level2(c))
        val third = if (c.soft2 != 0) c.soft2 + 1 else second
        for ((i, register) in DYING.withIndex()) write(register + third, of(7 + i))
    }

    companion object {
        const val ADDRESS = 0x388
        const val VALUE = 0x389
        const val STEERING = 9
        const val FIRST_DRUM = 6
        /** The loudness that is none. */
        const val QUIET = 0x3F
        /** In the register of a channel's octave: its key is down. */
        const val KEY = 0x20
        /** The registers of how a note begins and ends, of both operators. */
        private val DYING = intArrayOf(0x60, 0x63, 0x80, 0x83)

        private const val BENDS = 0x382
        private const val CHANNELS = 0x84A
        private const val OPERATORS = 0x85E
        private const val NUMBERS = 0x867
        private const val INSTRUMENTS = 0x1873
    }
}
