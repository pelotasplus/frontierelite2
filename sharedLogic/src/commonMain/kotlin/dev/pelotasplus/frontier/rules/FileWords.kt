package dev.pelotasplus.frontier.rules

import dev.pelotasplus.frontier.data.Fields

/** What the preferences and the lists of files remember (el2m10). */
class FileWords(data: Fields) {
    private val bytes = data.bytes

    /** DS:464a: which of its pages is open, 0 for none. */
    var mode by data.u8(0x464A)
    /** DS:5b97: the way, with a `\` at its end. ORIGINAL BUG: what is longer than its place runs on into the name of the last file. */
    var path: String
        get() = text(PATH)
        set(value) = put(PATH, value)
    /** DS:5bdb and 5bf1: the file that was loaded or saved last, and its size, 0 for none. */
    var lastFile: String
        get() = text(LAST_FILE)
        set(value) = put(LAST_FILE, value)
    var lastSize by data.i32(0x5BF1)
    /** DS:55b9: `._01`; without its first byte it is off. */
    var ending: String
        get() = text(ENDING)
        set(value) = put(ENDING, value)
    /** DS:1fa5: a file may not be longer. */
    var largest by data.u16(0x1FA5)
    /** DS:53a3: the tune that plays, below 0 none. */
    var tune by data.s16(0x53A3)

    /** The endings of names go off or on. */
    fun turnEnding() { bytes[ENDING] = (bytes[ENDING].toInt() xor '.'.code).toByte() }

    /** el2m10:157b: from ._01 to ._99, then ._00. */
    fun countUp() {
        for (at in ENDING + 3 downTo ENDING + 2) {
            bytes[at]++
            if (bytes[at].toInt() and 0xFF <= '9'.code) return
            bytes[at] = '0'.code.toByte()
        }
    }

    /**
     * el2m10:1727: into a [folder]. ORIGINAL BUG: a way that is too long is entered without its end, and what stands behind the 43h
     * bytes then belongs to it.
     */
    fun down(folder: String) {
        var at = PATH + path.length
        for (c in folder + "\u0000") {
            if (at >= PATH_END) return
            bytes[at++] = c.code.toByte()
        }
        if (at < PATH_END) {
            bytes[at - 1] = '\\'.code.toByte()
            bytes[at] = 0
        }
    }

    /** Back over the last folder; in the root it stays. No: nothing has changed. */
    fun up(): Boolean {
        val cut = path.dropLast(1).lastIndexOf('\\')
        if (cut <= 0) return false
        bytes[PATH + cut + 1] = 0
        return true
    }

    // A letter is a byte of the code page of the PC.
    private fun text(at: Int) = (at..<bytes.size).asSequence().map { bytes[it].toInt() and 0xFF }.takeWhile { it != 0 }.map(Int::toChar).joinToString("")
    private fun put(at: Int, text: String) {
        for ((n, c) in text.withIndex()) bytes[at + n] = c.code.toByte()
        bytes[at + text.length] = 0
    }

    private companion object {
        const val PATH = 0x5B97
        const val PATH_END = 0x5BDA
        const val LAST_FILE = 0x5BDB
        const val ENDING = 0x55B9
    }
}
