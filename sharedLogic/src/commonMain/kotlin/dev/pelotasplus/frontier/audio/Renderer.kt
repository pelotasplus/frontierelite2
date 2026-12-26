package dev.pelotasplus.frontier.audio

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Samples for a device of the [rate], out of what was [post]ed. It belongs to one thread. Passes come when a screen is drawn, and sound may
 * not wait: some ticks lie ready, and each is played a little shorter or longer, so that they never run out and never pile up.
 */
class Renderer internal constructor(rate: Int, private val voiceOf: (Card) -> Voice?) {
    constructor(rate: Int) : this(rate, { card ->
        when (card) {
            Card.ADLIB -> Opl2()
            Card.SPEAKER -> Beeper()
            Card.NONE -> null
        }
    })

    private class Tick(val card: Card, val writes: IntArray)

    private val ticks = ArrayDeque<Tick>()
    private var card = Card.NONE
    private var voice: Voice? = null

    /** How many ticks wait to be played. */
    val waiting get() = ticks.size

    // The tick that plays, its next write, and its samples: how many are gone and how many it has.
    private var now = NOTHING
    private var written = 0
    private var gone = 0
    private var length = 0
    private var rest = 0.0
    private var isPlaying = false

    /** From 0 to 1: it goes down when nothing is left to play. */
    private var level = 0f

    private val step = Opl2.RATE.toDouble() / rate
    private val filter = Array(PHASES) { kernel(it.toDouble() / PHASES, minOf(1.0, 1 / step) * 0.95) }
    private val history = FloatArray(TAPS)
    private var newest = 0
    private var position = 0.0

    fun post(played: Played) {
        for (n in 0..<played.ticks) ticks.addLast(Tick(played.card, played.of(n)))
        if (ticks.size > MOST) catchUp()
    }

    /** The next sample, from -1 to 1. */
    fun next(): Float {
        position += step
        while (position >= 1) {
            position -= 1
            newest = (newest + 1) % TAPS
            history[newest] = sample()
        }
        val taps = filter[(position * PHASES).toInt()]
        var sum = 0f
        var at = newest
        for (i in 0..<TAPS) {
            sum += history[at] * taps[i]
            at = if (at == 0) TAPS - 1 else at - 1
        }
        return sum.coerceIn(-1f, 1f)
    }

    private fun sample(): Float {
        if (!isPlaying && ticks.size >= READY) isPlaying = true
        if (isPlaying && gone >= length && !begin()) {
            // Nothing is there: what sounds goes on, and fades.
            level = maxOf(0f, level - 1f / FADES)
            if (level == 0f) isPlaying = false
        } else if (isPlaying) {
            level = minOf(1f, level + 1f / COMES)
            if (gone and 1 == 0 && written < now.size) write(now[written++])
            gone++
        }
        return if (isPlaying) (voice?.next() ?: 0) * level * GAIN else 0f
    }

    /** The next tick. No: there is none. */
    private fun begin(): Boolean {
        val tick = ticks.removeFirstOrNull() ?: return false
        take(tick)
        val fits = TICK * when {
            ticks.size > MANY -> 1 - BEND
            ticks.size < FEW -> 1 + BEND
            else -> 1.0
        } + rest
        length = fits.toInt()
        rest = fits - length
        // The card needs its time for each.
        length = maxOf(length, 2 * now.size)
        return true
    }

    private fun take(tick: Tick) {
        if (tick.card != card) {
            card = tick.card
            voice = voiceOf(card)
        }
        now = tick.writes
        written = 0
        gone = 0
        length = 0
    }

    /** After a long wait: what is too late is done, and not heard. */
    private fun catchUp() {
        finish()
        while (ticks.size > READY) {
            take(ticks.removeFirst())
            finish()
        }
    }

    private fun finish() {
        // The last write was one sample ago.
        if (gone and 1 == 1) voice?.next()
        while (written < now.size) {
            write(now[written++])
            repeat(2) { voice?.next() }
        }
        length = 0
    }

    private fun write(word: Int) { voice?.write(word ushr 8, word and 0xFF) }

    internal companion object {
        val NOTHING = IntArray(0)

        /** The driver counts 1,193,182 / 5,899 ticks a second. */
        const val TICK = Opl2.RATE * 5899.0 / 1_193_182

        /** With so many it begins. Two passes make them. */
        const val READY = 16
        const val FEW = 10
        const val MANY = 18
        const val MOST = 60
        const val BEND = 1.0 / 64

        /** In samples of the card: 100 ms and 10 ms. */
        const val FADES = Opl2.RATE / 10
        const val COMES = Opl2.RATE / 100

        /** The cards are quiet by nature. */
        const val GAIN = 2f / 32768

        const val TAPS = 16
        const val PHASES = 256

        /** Windowed sinc; tap i is the sample i before the newest. */
        fun kernel(phase: Double, cutoff: Double): FloatArray {
            val taps = DoubleArray(TAPS) { i ->
                val x = i + phase - TAPS / 2
                val sinc = if (x == 0.0) cutoff else sin(PI * cutoff * x) / (PI * x)
                sinc * (0.5 + 0.5 * cos(2 * PI * x / (TAPS + 1)))
            }
            val sum = taps.sum()
            return FloatArray(TAPS) { (taps[it] / sum).toFloat() }
        }
    }
}
