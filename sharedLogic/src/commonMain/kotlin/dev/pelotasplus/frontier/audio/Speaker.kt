package dev.pelotasplus.frontier.audio

import dev.pelotasplus.frontier.data.Program

/** el2spk: the PC's own loudspeaker. One voice, thirteen effects, no tune and no engine. */
class Speaker(program: Program, game: Switchboard) : Driver(program["el2spk"], game) {
    private var seed by memory.word(0x19E)
    private var flags by memory.byte(0x1A0)
    private var at by memory.word(0x1A1)
    private var shape by memory.word(0x1A3)
    private var note by memory.byte(0x1A5)
    private var length by memory.byte(0x1A6)
    private var wait by memory.byte(0x1A7)
    private var used by memory.word(0x1A8)
    private var hold by memory.byte(0x1B6)
    private var gate = 0

    private fun isSet(flag: Int) = flags and flag != 0

    override fun start(into: Writes) {
        flags = ENDED or SILENT
        begin(0)
    }

    override fun close(into: Writes) {
        begin(0)
        next(into)
    }

    override fun effect(n: Int) {
        if (n != CLICK || game.hasBeeps) ask(n)
    }

    override fun near(n: Int, distance: Int) {
        if (isNear(distance, BY_DISTANCE)) ask(n)
    }

    override fun loud(n: Int, loudness: Int) {
        if (loudness != 0) ask(n)
    }

    override fun endEffects() = begin(0)
    override fun hum(thrust: Int, height: Int) = Unit
    override fun tune(n: Int) = Unit
    override fun endTune() = Unit
    override fun cutTune() = Unit

    private fun ask(effect: Int) {
        val sound = memory.u8(BY_EFFECT + effect)
        if (game.hasEffects && sound and NONE == 0) begin(sound)
    }

    private fun begin(sound: Int) {
        at = memory.u16(PROGRAMS + 2 * sound)
        flags = (flags or NEXT) and ENDED.inv()
    }

    override fun tick(into: Writes) {
        if (isSet(ENDED)) return
        if (isSet(NEXT)) next(into)
        step(into)
    }

    private fun open(isOpen: Boolean, into: Writes) {
        gate = if (isOpen) gate or 3 else gate and 0xFE
        into.add(GATE, gate)
    }

    private fun play(divider: Int, into: Writes) {
        into.add(MODE, 0xB6)
        into.add(DIVIDER, divider)
        into.add(DIVIDER, divider shr 8)
    }

    /** The divider of a note. */
    private fun of(note: Int) = memory.u16(DIVIDERS + 2 * note)

    /** el2spk:03b7: the next line of the program. */
    private fun next(into: Writes) {
        flags = flags and (ENDED or NEXT or NOISE or ENDLESS).inv()
        val first = memory.u8(at)
        if (first == END || first == REST) {
            flags = flags or SILENT or if (first == END) ENDED else 0
            open(false, into)
            if (first == REST) {
                wait = memory.u8(at + 1)
                at += 2
            }
            return
        }
        shape = memory.u16(SHAPES + 2 * first)
        val new = memory.u8(at + 1)
        length = memory.u8(at + 2)
        if (new != SAME) {
            note = new
            play(of(note), into)
        }
        if (length == 0) flags = flags or ENDLESS
        wait = 0
        hold = 0
        used = STACK
        at += 3
        if (isSet(SILENT)) {
            flags = flags and SILENT.inv()
            open(true, into)
        }
    }

    /** el2spk:044b. */
    private fun step(into: Writes) {
        if (wait != 0) {
            wait--
            if (wait == 0) flags = flags or NEXT
            return
        }
        if (hold != 0) hold-- else shape(into)
        if (isSet(NOISE)) noise(into)
        if (isSet(ENDLESS)) return
        if (length != 0) length-- else flags = flags or NEXT
    }

    /** A shape says how far the note moves with each tick. */
    private fun shape(into: Writes) {
        var at = shape
        // One without a move goes round for good in the original.
        repeat(Memory.SIZE) {
            val code = memory.u8(at++)
            when (code) {
                HOLD -> {
                    hold = memory.u8(at)
                    shape = at + 1
                    return
                }
                LAST -> {
                    length = 0
                    flags = flags and ENDLESS.inv()
                    return
                }
                REPEAT -> {
                    at++
                    memory.put16(used, at)
                    memory.put8(used + 2, memory.u8(at - 1))
                    used += 3
                }
                REPEATED -> {
                    val top = used
                    memory.put8(top - 1, memory.u8(top - 1) - 1)
                    if (memory.u8(top - 1) != 0) at = memory.u16(top - 3) else used -= 3
                }
                NOISE_ON -> flags = flags or NOISE
                NOISE_OFF -> flags = flags and NOISE.inv()
                else -> {
                    note += code
                    shape = at
                    if (!isSet(NOISE)) play(of(note), into)
                    return
                }
            }
        }
    }

    /** el2spk:0547: a note by dice of its own. */
    private fun noise(into: Writes) {
        val whole = (seed shl 8 or 0xFD) - 2 * seed
        val low = whole and 0xFFFF
        val high = whole shr 16 and 0xFF
        seed = (low - high and 0xFFFF) + if (low < high) 1 else 0
        play(of((seed and 0x3F) + note and 0xFF) + (seed shr 8), into)
    }

    private companion object {
        const val BY_EFFECT = 0x93
        const val BY_DISTANCE = 0xC5
        const val DIVIDERS = 0x1B7
        const val PROGRAMS = 0x61F
        const val SHAPES = 0x672
        const val STACK = 0x1AA

        const val ENDED = 1
        const val NEXT = 2
        const val SILENT = 4
        const val NOISE = 8
        const val ENDLESS = 0x10

        const val END = 0xFF
        const val REST = 0xFE
        const val SAME = 0xFF
        const val HOLD = 0x80
        const val REPEAT = 0x81
        const val REPEATED = 0x82
        const val LAST = 0x83
        const val NOISE_ON = 0x7F
        const val NOISE_OFF = 0x7E

        const val DIVIDER = 0x42
        const val MODE = 0x43
        const val GATE = 0x61
    }
}
