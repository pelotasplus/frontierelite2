package dev.pelotasplus.frontier.audio

/** The PC's loudspeaker: a square wave of timer 2, let through by port 61h. Around 0, so that silence is nothing and no level. */
internal class Beeper : Voice {
    private var isOpen = false
    private var low = -1

    /** Of one whole swing, in ticks of the timer. */
    private var divider = 0

    /** Where in the swing it is. */
    private var at = 0

    override fun write(port: Int, value: Int) {
        when (port) {
            // Timer 2, low byte and high byte, square wave: the driver sets no other.
            0x43 -> low = -1
            0x42 -> if (low < 0) low = value else {
                divider = value shl 8 or low
                if (divider == 0) divider = 0x10000
                low = -1
                at = 0
            }
            0x61 -> isOpen = value and 3 == 3
        }
    }

    /** What it was on average in this sample, which cuts off what is too high for it. */
    override fun next(): Int {
        if (divider < 2) return 0
        val half = divider + 1 shr 1
        var up = 0
        var left = TICKS
        while (left > 0) {
            val whole = minOf(left, (if (at < half) half else divider) - at)
            if (at < half) up += whole
            left -= whole
            at += whole
            if (at == divider) at = 0
        }
        return if (isOpen) LOUDNESS * (2 * up - TICKS) / TICKS else 0
    }

    private companion object {
        /** Of the timer in one sample: both come from one crystal, 14,318,180 / 12 and 14,318,180 / 288. */
        const val TICKS = 24

        /** As loud as one voice of the other card. */
        const val LOUDNESS = 4084
    }
}
