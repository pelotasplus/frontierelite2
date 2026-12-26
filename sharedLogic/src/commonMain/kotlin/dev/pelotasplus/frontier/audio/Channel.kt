package dev.pelotasplus.frontier.audio

/** One of the ten channels of el2adlib: 43h bytes of its [memory] at [at]. The last one makes no sound, it only steers the others. */
internal class Channel(val memory: Memory, val at: Int) {
    var loudness by memory.byte(at)
    /** Where its program goes on. */
    var next by memory.word(at + 3)
    var wait by memory.byte(at + 5)
    var count by memory.byte(at + 6)
    var octave by memory.byte(at + 7)
    var rank by memory.byte(at + 8)
    var depth by memory.byte(at + 9)
    var semitones by memory.byte(at + 0x12)
    var slideSpeed by memory.byte(at + 0x13)
    var slideSum by memory.byte(at + 0x14)
    var slide by memory.word(at + 0x15)
    var swing by memory.word(at + 0x17)
    var swingShift by memory.byte(at + 0x19)
    var swingLeft by memory.byte(at + 0x1A)
    var swingSteps by memory.byte(at + 0x1B)
    var swingDelay by memory.byte(at + 0x1C)
    var swingSpeed by memory.byte(at + 0x1D)
    var swingSum by memory.byte(at + 0x1E)
    var swingWait by memory.byte(at + 0x1F)
    var more by memory.byte(at + 0x20)
    var offAt by memory.byte(at + 0x21)
    var detune by memory.byte(at + 0x24)
    var pace by memory.byte(at + 0x25)
    var paceSum by memory.byte(at + 0x26)
    var number by memory.byte(at + 0x27)
    var block by memory.byte(at + 0x28)
    /** [number] and [block]. */
    var both by memory.word(at + 0x27)
    /** The address of what goes on under a note, as the original keeps it. */
    var pitchHook by memory.word(at + 0x29)
    var operatorHook by memory.word(at + 0x2B)
    var eighths by memory.byte(at + 0x2D)
    var level1 by memory.byte(at + 0x2E)
    var level2 by memory.byte(at + 0x2F)
    var extra by memory.byte(at + 0x30)
    var adds by memory.byte(at + 0x31)
    var soft1 by memory.byte(at + 0x32)
    var soft2 by memory.byte(at + 0x33)
    var softness by memory.byte(at + 0x34)
    var cut by memory.byte(at + 0x35)
    var byDice by memory.byte(at + 0x36)
    var rowSpeed by memory.byte(at + 0x39)
    var rowSum by memory.byte(at + 0x3A)
    var rowLast by memory.byte(at + 0x3B)
    var rowAt by memory.byte(at + 0x3C)
    var rowRegister by memory.byte(at + 0x3D)
    var row by memory.word(at + 0x3E)
    var follows by memory.byte(at + 0x40)
    var note by memory.byte(at + 0x41)
    var bend by memory.byte(at + 0x42)

    fun clear() {
        for (i in 3..<SIZE) memory.put8(at + i, 0)
        pace = 0xFF
        pitchHook = NOTHING
        operatorHook = NOTHING
        cut = 1
    }

    /** Where the program goes on after [depth] calls. */
    fun way(depth: Int) = at + 0x0A + (2 * depth and 0xFF)

    companion object {
        private const val SIZE = 0x43
        const val NOTHING = 0x169C
        const val VIBRATO = 0x169D
        const val SLIDE = 0x173C
        const val ROW = 0x1708
    }
}
