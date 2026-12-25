package dev.pelotasplus.frontier.draw

import dev.pelotasplus.frontier.data.Bytes

/**
 * Hands out the colour numbers 80h to ffh to what the 3D view asks for (el2mcga3:59ce to 5d49, DS:0a22 to 1f20). A pass begins
 * with [free], then [ask]s for entries, and only [settle] gives them numbers: [shade]. An entry that is not asked for again
 * keeps its number for a while.
 */
class Colours {
    private val states = IntArray(ENTRIES) { if (it < GREYS) FIXED else UNUSED }
    private val shades = IntArray(ENTRIES) { if (it < GREYS) 0x10 + it else 0 }
    private val colours = IntArray(ENTRIES)
    private val list = ByteArray(LIST)
    private val entries = ByteArray(0x1000) { NONE.toByte() }
    private var at = 0

    /** The colour behind everything, entry 7fh: three parts of six bits, a byte each. */
    var air = 0x030317

    init {
        for (i in 0..<GREYS) entries[0x111 * (15 - i)] = i.toByte()
        free()
    }

    fun ask(colour: Int): Int {
        val wanted = colour and 0xFFF
        var entry = entries[wanted].toInt() and 0xFF
        if (entry == NONE) {
            entry = listed(at)
            if (entry == NONE) return entries[0].toInt() and 0xFF
            at++
            entries[wanted] = entry.toByte()
            states[entry] = ASKED
            colours[entry] = wanted
        } else if (states[entry] >= OLD) states[entry] = USED
        return entry
    }

    fun shade(entry: Int): Int = if (entry < ENTRIES) shades[entry] else listed(1)

    private fun listed(at: Int) = list[at].toInt() and 0xFF

    /** Everything grows older; entries nobody holds are listed. */
    fun free() {
        var n = 0
        for (i in 0..<ENTRIES) {
            val state = states[i]
            if (state > OLD) states[i] = state - 1
            if (state == STAND_IN) {
                entries[colours[i]] = NONE.toByte()
                states[i] = UNUSED
            }
            if (state == STAND_IN || state == UNUSED) list[n++] = i.toByte()
        }
        list[n] = NONE.toByte()
        at = 0
    }

    /** Numbers for all that was asked for: free ones first, then those of old entries; when there is none, the number of a darker colour. */
    fun settle() {
        val holder = IntArray(0x100) { -1 }
        for (i in 0..<ENTRIES) if (states[i] >= OLD) holder[shades[i]] = i
        var n = 0
        for (number in 0x80..0xFF) if (holder[number] < 0) {
            list[n++] = number.toByte()
            list[n++] = NONE.toByte()
        }
        for (number in 0x80..0xFF) if (holder[number] >= 0 && states[holder[number]] == OLD) {
            list[n++] = number.toByte()
            list[n++] = holder[number].toByte()
        }
        list[n] = 0
        at = 0
        for (i in 0..<ENTRIES) {
            if (states[i] != ASKED) continue
            val number = listed(at)
            if (number == 0) {
                standIn(i)
                continue
            }
            val old = listed(at + 1)
            at += 2
            if (old != NONE) {
                states[old] = UNUSED
                entries[colours[old]] = NONE.toByte()
            }
            states[i] = USED
            shades[i] = number
        }
    }

    private fun standIn(entry: Int) {
        var colour = colours[entry]
        while (colour != 0) for (step in PARTS) {
            if (colour and 15 * step == 0) continue
            colour -= step
            val other = entries[colour].toInt() and 0xFF
            if (other == NONE || states[other] == ASKED) continue
            if (states[other] >= OLD) states[other] = USED
            states[entry] = STAND_IN
            shades[entry] = shades[other]
            return
        }
    }

    /** The numbers that stand for a colour of this pass. */
    internal fun given(): List<Int> = (0..<ENTRIES).filter { states[it] >= OLD }.map { shades[it] }

    fun palette(fixed: ByteArray): Palette {
        val rgb = fixed.copyOf(768)
        for (part in 0..2) rgb[3 * 0x7F + part] = (air shr 16 - 8 * part).toByte()
        for (i in 0..<ENTRIES) if (states[i] >= OLD) {
            for (part in 0..2) rgb[3 * shades[i] + part] = (4 * (colours[i] shr 8 - 4 * part and 15) + 3).toByte()
        }
        return Palette(rgb)
    }

    /** The original's 5,375 bytes from DS:0a22 on. */
    fun load(state: ByteArray) {
        val from = Bytes(state)
        for (i in 0..<ENTRIES) {
            states[i] = from.u8(4 * i)
            shades[i] = from.u8(4 * i + 1)
            colours[i] = from.u16(4 * i + 2)
        }
        from.copy(4 * ENTRIES, LIST).copyInto(list)
        at = from.u16(4 * ENTRIES + LIST) - LISTED_FROM
        from.copy(4 * ENTRIES + LIST + 2, entries.size).copyInto(entries)
    }

    fun state(): ByteArray {
        val out = ByteArray(4 * ENTRIES + LIST + 2 + entries.size)
        for (i in 0..<ENTRIES) {
            out[4 * i] = states[i].toByte()
            out[4 * i + 1] = shades[i].toByte()
            out[4 * i + 2] = colours[i].toByte()
            out[4 * i + 3] = (colours[i] shr 8).toByte()
        }
        list.copyInto(out, 4 * ENTRIES)
        out[4 * ENTRIES + LIST] = (at + LISTED_FROM).toByte()
        out[4 * ENTRIES + LIST + 1] = (at + LISTED_FROM shr 8).toByte()
        entries.copyInto(out, 4 * ENTRIES + LIST + 2)
        return out
    }

    private companion object {
        const val ENTRIES = 255
        const val GREYS = 16
        const val LIST = 257
        const val NONE = 0xFF
        const val LISTED_FROM = 0x0E1E
        const val FIXED = 0
        const val STAND_IN = 1
        const val ASKED = 2
        const val UNUSED = 3
        const val OLD = 4
        const val USED = 6
        val PARTS = intArrayOf(0x100, 0x10, 1)
    }
}
