package dev.pelotasplus.frontier.audio

import dev.pelotasplus.frontier.data.Program

/** el2adlib: tunes and effects for an AdLib card. Each is a program of one channel, asked for by an order; a tune's first program begins the others. */
class Adlib(program: Program, game: Switchboard) : Driver(program["el2adlib"], game), Commands.Songs {
    private val chip = Chip(memory)
    private val commands = Commands(chip, this)
    private var isBusy by memory.byte(0x92)
    private var clock by memory.word(0x93)
    private var hum by memory.word(0xC3)
    private var isPlaying by memory.byte(0x566)
    private var orders by memory.word(0x588)
    private var putAt by memory.word(0x598)
    private var takeAt by memory.word(0x59A)

    override fun start(into: Writes) {
        orders = memory.u16(ORDERS)
        silence(into)
        putAt = 0
        takeAt = 0
        game.tune = -1
        endEffects()
    }

    override fun close(into: Writes) = silence(into)

    private fun silence(into: Writes) {
        chip.into = into
        isPlaying = 0
        chip.silence()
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

    private fun ask(effect: Int) {
        val order = memory.u8(BY_EFFECT + effect)
        if (!game.hasEffects || order and NONE != 0) return
        ENDURING.firstOrNull { it.order == order }?.let { it ->
            val isHeard = memory.u16(it.counter) != 0
            memory.put16(it.counter, it.ticks)
            if (isHeard) return
        }
        order(order)
    }

    /** el2adlib:0152: into the instrument's two loudnesses. No hum while a tune plays. */
    override fun hum(thrust: Int, height: Int) {
        if (!game.hasEffects || game.tune >= 0) return
        val far = 0x3F - (height - 0xAE and 0xFFFF shr 2) and 0xFF
        memory.put8(HUM_FIRST, minOf(far, 0x3F) shl 2)
        memory.put8(HUM_SECOND, minOf(thrust, 0x3F).inv() and 0x3F)
        if (hum == 0) order(HUM_ON)
        hum = HUM_LASTS
    }

    /** el2adlib:01d2. */
    override fun tune(n: Int) {
        if (if (n >= 0) !game.hasMusic else game.tune != -1) return
        val found = nextTune(n, game) ?: return
        game.tune = found
        order(FIRST_TUNE + found)
    }

    override fun endTune() {
        if (!game.isEndless) cutTune()
    }

    override fun cutTune() {
        order(SILENCE)
        game.tune = -1
    }

    override fun endEffects() {
        order(0)
        for (it in ENDURING) memory.put16(it.counter, 0)
        hum = 1
    }

    /** Sixteen fit between two steps; one more and the oldest are lost. */
    fun order(n: Int) {
        memory.put8(RING + putAt, n)
        putAt = putAt + 1 and 15
    }

    override fun tick(into: Writes) {
        if (isBusy != 0) return
        // Tune 4 plays this too, so it has to stand there.
        isBusy = 1
        chip.into = into
        countDown()
        val before = clock
        clock = before - STEP
        if (before < STEP) {
            clock += ROUND
            while (takeAt != putAt) {
                begin(memory.u8(RING + takeAt), false)
                takeAt = takeAt + 1 and 15
            }
            step()
            commands.countBeat()
        }
        isBusy = 0
    }

    /** The hum and the enduring effects end when nobody asks for them any more. */
    private fun countDown() {
        if (hum != 0) {
            hum--
            if (hum == 0) order(HUM_OFF)
        }
        for (it in ENDURING) {
            val left = memory.u16(it.counter)
            if (left != 0) memory.put16(it.counter, left - 1)
            if (left == 1) order(it.end)
        }
    }

    override fun begin(order: Int) = begin(order, true)

    /** el2adlib:08c1 and 0a95: a program starts when its rank is not below that of what its channel plays. */
    private fun begin(order: Int, isAlways: Boolean) {
        val at = memory.u16(orders + 2 * order)
        val n = memory.u8(at)
        val rank = memory.u8(at + 1)
        val c = chip.channel(n)
        if (rank.toByte() < c.rank.toByte()) return
        c.clear()
        c.rank = rank
        c.next = at + 2
        c.paceSum = 0xFF
        c.wait = 1
        isPlaying = 1
        if (isAlways || n != Chip.STEERING) chip.letGo(n)
    }

    override fun over() {
        game.tune = -1
        if (game.isEndless) tune(-1)
    }

    /** el2adlib:0974: one step of all channels, the steering one first. */
    private fun step() {
        if (isPlaying == 0) return
        chip.now = Chip.STEERING
        do {
            val c = chip.channel(chip.now)
            if (c.wait != 0 && goOn(c)) {
                when (c.pitchHook) {
                    Channel.VIBRATO -> swing(c)
                    // ORIGINAL BUG: a slide that comes to 0 takes the step from this channel's row and from all channels after it.
                    Channel.SLIDE -> if (slide(c)) return
                }
                if (c.operatorHook == Channel.ROW) row(c)
            }
            chip.now--
        } while (chip.now and 0x80 == 0)
    }

    /** No: the channel has stopped, and nothing goes on under a note. */
    private fun goOn(c: Channel): Boolean {
        chip.operator = chip.operatorOf(chip.now)
        if (c.follows != 0) c.pace = memory.u8(PACE)
        val whole = c.paceSum + c.pace
        c.paceSum = whole
        if (whole <= 0xFF) return true
        c.wait--
        if (c.wait != 0) {
            var left = c.wait
            if (left == c.offAt) left = chip.release(c, left)
            if (left == c.cut && chip.now != Chip.STEERING) chip.release(c, left)
            return true
        }
        commands.at = c.next
        repeat(LONGEST) {
            val code = commands.byte()
            val argument = commands.byte()
            if (code and 0x80 != 0) {
                commands.run(code, c, argument)?.let { return it }
                return@repeat
            }
            chip.pitch(c, code)
            chip.strike(c)
            chip.rest(c, argument)
            if (c.soft1 != 0 || c.soft2 != 0 || c.softness != 0) {
                c.softness = commands.byte()
                chip.write(chip.operator + 0x43, chip.level2(c))
                chip.write(chip.operator + 0x40, chip.level1(c))
            }
            if (chip.length != 0) {
                c.next = commands.at
                return true
            }
        }
        // Here the original would go round for good.
        c.wait = 0
        return false
    }

    /** el2adlib:169d. */
    private fun swing(c: Channel) {
        if (c.swingWait != 0) {
            c.swingWait--
            return
        }
        val whole = c.swingSum + c.swingSpeed
        c.swingSum = whole
        if (whole <= 0xFF) return
        val by = c.swing
        c.swingLeft--
        val now = if (c.swingLeft == 0) {
            c.swingLeft = c.swingSteps
            c.swing = -by
            c.swing
        } else by
        val value = (c.both and 0x3FF) + now and 0xFFFF
        c.number = value
        c.block = c.block and 0xFC or (value shr 8)
        chip.sendPitch(c)
    }

    /** el2adlib:173c. Yes: the number came out as 0. */
    private fun slide(c: Channel): Boolean {
        val whole = c.slideSum + c.slideSpeed
        c.slideSum = whole
        if (whole <= 0xFF) return false
        val by = c.slide.toShort().toInt()
        var value = (c.both and 0x3FF) + by
        var octave = c.block and 0x1C
        var isBroken = false
        if (by >= 0) {
            if (value.toShort() >= HIGHEST) {
                value = value shr 1
                isBroken = value and 0x3FF == 0
                octave = octave + 4 and 0x1C
            }
        } else if (value.toShort() <= LOWEST) {
            value = value shl 1
            isBroken = value and 0x3FF == 0
            octave = octave - 4 and 0x1C
        }
        // ORIGINAL BUG: then it takes a word too many from the stack, and the note jumps to 269h.
        value = if (isBroken) 0x269 else value and 0x3FF
        c.number = value
        c.block = value shr 8 or octave or (c.block and Chip.KEY)
        chip.sendPitch(c)
        return isBroken
    }

    /** el2adlib:1708: one register of the operators runs backwards through a row of values, again and again. */
    private fun row(c: Channel) {
        val whole = c.rowSum + c.rowSpeed
        c.rowSum = whole
        if (whole <= 0xFF) return
        c.rowAt--
        if (c.rowAt and 0x80 != 0) c.rowAt = c.rowLast
        chip.write(c.rowRegister + chip.operator, memory.u8(c.row + c.rowAt))
    }

    /** An effect that goes on: asked for again it lasts longer. */
    private class Enduring(val order: Int, val counter: Int, val ticks: Int, val end: Int)

    private companion object {
        const val BY_EFFECT = 0x95
        const val BY_DISTANCE = 0xC7
        const val PACE = 0x568
        const val RING = 0x59C
        const val ORDERS = 0x1871
        const val HUM_FIRST = 0x66F0
        const val HUM_SECOND = 0x66EA
        const val HUM_LASTS = 0xC8
        const val HUM_ON = 0x21
        const val HUM_OFF = 0x22
        const val SILENCE = 0x23
        const val FIRST_TUNE = 0x32

        /** 147h of each 38eh ticks bring a step: 72.7 a second. */
        const val STEP = 0x147
        const val ROUND = 0x38E

        /** Beyond them a slide goes on in the next octave. */
        const val HIGHEST = 0x2DE
        const val LOWEST = 0x184

        /** More commands in a row than fit into the memory. */
        const val LONGEST = 0x10000

        val ENDURING = listOf(Enduring(0x18, 0xBD, 0x190, 0x19), Enduring(0x0D, 0xBF, 0x258, 0x0E), Enduring(0x0B, 0xC1, 0x258, 0x0C), Enduring(0x1D, 0xC5, 0x190, 0x1E))
    }
}
