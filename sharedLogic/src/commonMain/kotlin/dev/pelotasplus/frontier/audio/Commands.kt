package dev.pelotasplus.frontier.audio

/** What the programs of el2adlib can say, 80h to c9h; a smaller number is a note. All others end the channel, as 88h does. */
internal class Commands(private val chip: Chip, private val songs: Songs) {
    private val memory = chip.memory

    /** Where the program is read. */
    var at = 0
    private var pace by memory.byte(0x568)
    private var depths by memory.byte(0x56E)
    private var beat by memory.byte(0x57F)
    private var beatLeft by memory.byte(0x580)
    private var beatSum by memory.byte(0x581)
    private var beats by memory.byte(0x582)
    private var half by memory.byte(0x583)

    /** What a command needs of the whole driver. */
    interface Songs {
        /** A program begins on its channel. */
        fun begin(order: Int)

        /** The tune is over. */
        fun over()
    }

    fun byte(): Int = memory.u8(at).also { at = at + 1 and Memory.MOST }

    /** The low byte first. */
    private fun word(low: Int) = low or (byte() shl 8)

    /** el2adlib:1494. */
    fun countBeat() {
        val whole = beatSum + pace
        beatSum = whole
        if (whole <= 0xFF) return
        beatLeft--
        if (beatLeft == 0) {
            beatLeft = beat
            beats++
        }
    }

    /** Null: read on. Else the step of the channel is over; no: it has stopped or waits, and nothing goes on under it. */
    fun run(code: Int, c: Channel, a: Int): Boolean? {
        when (code) {
            0x80 -> c.count = a
            0x81 -> {
                c.count--
                if (c.count != 0) at = word(a) else byte()
            }
            0x82 -> if (a != 0xFF) songs.begin(a)
            0x83 -> c.cut = a
            0x84 -> at = word(a)
            0x85 -> {
                memory.put16(c.way(c.depth), at + 1)
                c.depth++
                at = word(a)
            }
            0x86 -> {
                c.depth--
                at = memory.u16(c.way(c.depth))
            }
            0x87 -> c.octave = a
            0x89 -> {
                chip.rest(c, a)
                c.next = at
                chip.release(c)
                return waits()
            }
            0x8A -> chip.write(a, byte())
            0x8B -> {
                chip.pitch(c, a)
                chip.rest(c, byte())
                c.next = at
                return waits()
            }
            0x8C -> c.semitones = a
            0x8D -> {
                c.rowSum = a
                c.rowSpeed = a
                c.rowLast = byte()
                c.rowAt = c.rowLast
                c.rowRegister = byte()
                c.row = word(byte())
                c.operatorHook = Channel.ROW
            }
            0x8E -> stop(chip.channel(a))
            0x90 -> chip.instrument(c, chip.instrumentAt(a), chip.operator)
            0x91 -> {
                c.slideSpeed = a
                c.slide = byte() shl 8 or byte()
                c.pitchHook = Channel.SLIDE
                c.slideSum = 0xFF
            }
            0x92 -> without {
                c.pitchHook = Channel.NOTHING
                c.slide = 0
            }
            0x93 -> c.detune = a
            0x95 -> {
                c.swingSpeed = a
                c.swingShift = byte()
                val steps = byte()
                c.swingLeft = steps + 1
                c.swingSteps = steps shl 1
                c.swingDelay = byte()
                c.pitchHook = Channel.VIBRATO
            }
            0x9A -> c.rank = a
            0x9C -> {
                beat = a shr 1
                beatLeft = a shr 1
                beatSum = 0xFF
                beats = 0
                half = 0
            }
            0x9D -> return awaitBeat(c, a)
            0x9E -> {
                c.more = a
                chip.loud(c, chip.now)
            }
            0xA0, 0xA1 -> {
                chip.rest(c, a)
                if (code == 0xA1) chip.strike(c)
                c.next = at
                return waits()
            }
            0xA4 -> c.eighths = a and 7
            0xA6 -> pace = a
            0xA7 -> without { c.operatorHook = Channel.NOTHING }
            0xA9 -> c.pace = a
            0xAB -> c.extra = a
            0xAC -> other(a) { _, value -> value }
            0xAD -> other(a) { it, value -> value + it.loudness }
            0xAE -> deep(a and 1 shl 7, 0x7F)
            0xAF -> deep(a and 1 shl 6, 0xBF)
            0xB0 -> {
                c.more += a
                chip.loud(c, chip.now)
            }
            0xB3 -> silence(a)
            0xB5 -> shake(c, a shl 8 or byte())
            0xB6 -> without { c.pitchHook = Channel.NOTHING }
            0xB9 -> {
                c.bend = a
                chip.tuneIn(c, true)
            }
            0xBA -> without { c.pace = pace }
            0xBB -> without {}
            0xBC -> c.byDice = a
            0xBD -> {
                val whole = a + c.pace
                c.pace = if (a < 0x80) minOf(whole, 0xFF) else if (whole and 0xFF < c.pace) whole else 1
            }
            0xBF, 0xC0, 0xC1 -> setDrums(c, a)
            0xC2 -> {
                chip.write(DEPTHS, (a and 0x1F).inv() and chip.drums or 0x20)
                chip.drums = a or chip.drums
                chip.into.add(Chip.VALUE, chip.drums or depths or 0x20)
            }
            0xC3 -> without {
                chip.drums = 0
                chip.write(DEPTHS, depths and 0xC0)
            }
            // ORIGINAL BUG: the value counts twice.
            0xC4 -> drums(a) { drum, value -> memory.put8(drum.passing, value); 2 * value + memory.u8(drum.own) + memory.u8(drum.lasting) }
            0xC5 -> drums(a) { drum, value ->
                memory.put8(drum.lasting, minOf(value + memory.u8(drum.own) + memory.u8(drum.lasting) + memory.u8(drum.passing) and 0xFF, Chip.QUIET))
                memory.u8(drum.lasting)
            }
            0xC6 -> drums(a) { drum, value -> memory.put8(drum.lasting, value); value + memory.u8(drum.own) + memory.u8(drum.passing) }
            0xC8 -> c.follows = a
            0xC9 -> {
                c.soft1 = a
                c.soft2 = byte()
            }
            else -> {
                c.rank = 0
                c.next = 0
                chip.release(c)
                if (chip.now == LEADING) songs.over()
                return false
            }
        }
        return null
    }

    /** A length of 0 does not end the step. */
    private fun waits(): Boolean? = if (chip.length != 0) true else null

    /** For a command that has no argument. */
    private inline fun without(what: () -> Unit) {
        at = at - 1 and Memory.MOST
        what()
    }

    private fun stop(other: Channel) {
        other.wait = 0
        other.rank = 0
        other.next = 0
    }

    /** One step after the other, until the bit of the beat has been 0 and is 1. */
    private fun awaitBeat(c: Channel, a: Int): Boolean? {
        val isOn = a and beats != 0
        if (half != 0) {
            if (isOn) {
                half = 0
                return null
            }
        } else if (!isOn) half++
        c.wait = 1
        c.next = at - 2
        return false
    }

    private inline fun other(n: Int, change: (Channel, Int) -> Int) {
        val now = chip.now
        val value = byte()
        chip.now = n
        val other = chip.channel(n)
        other.loudness = change(other, value)
        chip.loud(other, n)
        chip.now = now
    }

    private fun deep(bit: Int, others: Int) {
        depths = depths and others or bit
        chip.write(DEPTHS, depths)
    }

    private fun silence(n: Int) {
        val now = chip.now
        chip.now = n
        val other = chip.channel(n)
        stop(other)
        other.loudness = 0
        if (n != Chip.STEERING) {
            val operator = chip.operatorOf(n)
            chip.write(0xC0 + n, 0)
            chip.write(0x43 + operator, Chip.QUIET)
            chip.write(0x83 + operator, 0xFF)
            chip.write(0xB0 + n, 0)
        }
        chip.now = now
    }

    /** The note moves by the dice, for this moment only. */
    private fun shake(c: Channel, mask: Int) {
        val value = (c.block and 0x1F shl 8 or c.number) + (chip.random() and mask) and 0xFFFF
        chip.write(0xA0 + chip.now, value)
        chip.write(0xB0 + chip.now, value shr 8 or (c.block and Chip.KEY))
    }

    /** Where three parts of a drum's loudness are kept: the instrument's, a lasting and a passing one. */
    private class Drum(val bit: Int, val register: Int, val own: Int, val lasting: Int, val passing: Int)

    /** Channels 6 to 8 become five drums. No tune of the game does that. */
    private fun setDrums(c: Channel, first: Int) {
        val now = chip.now
        val operator = chip.operator
        var a = first
        for ((n, one, two) in DRUM_PARTS) {
            chip.now = n
            chip.operator = chip.operatorOf(n)
            val at = chip.instrumentAt(a)
            if (one != 0) memory.put8(one, memory.u8(at + 5))
            memory.put8(two, memory.u8(at + 6))
            chip.instrument(c, at, chip.operator)
            a = byte()
        }
        for ((n, block) in DRUM_BLOCKS) {
            memory.put8(block, a and 0x2F)
            chip.write(0xB0 + n, memory.u8(block))
            chip.write(0xA0 + n, byte())
            if (n < 8) a = byte()
        }
        chip.drums = 0x20
        chip.now = now
        chip.operator = operator
    }

    private inline fun drums(which: Int, of: (Drum, Int) -> Int) {
        val value = byte()
        for (drum in DRUMS) if (which and drum.bit != 0) chip.write(drum.register, minOf(of(drum, value) and 0xFF, Chip.QUIET))
    }

    private companion object {
        /** The end of this channel is the end of the tune. */
        const val LEADING = 2
        /** The register of deep tremolo and vibrato, and of the drums. */
        const val DEPTHS = 0xBD
        val DRUM_PARTS = listOf(Triple(6, 0, 0x570), Triple(7, 0x572, 0x571), Triple(8, 0x573, 0x574))
        val DRUM_BLOCKS = listOf(6 to 0x766, 7 to 0x7A9, 8 to 0x7EC)
        val DRUMS = listOf(Drum(1, 0x51, 0x572, 0x577, 0x57C), Drum(2, 0x55, 0x574, 0x579, 0x57E), Drum(4, 0x52, 0x573, 0x578, 0x57D),
            Drum(8, 0x54, 0x571, 0x576, 0x57B), Drum(0x10, 0x53, 0x570, 0x575, 0x57A))
    }
}
