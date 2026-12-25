package dev.pelotasplus.frontier.numbers

/** A time: whole days, and a fraction of a day in 2 to the power -32. */
data class Moment(val day: Int, val fraction: Int)

private fun time(day: Int, fraction: Int) = (day.toLong() shl 32) + fraction.toUInt().toLong()

/** The date of the game (main:021e). */
class Clock(var day: Int, var fraction: Int) {
    /**
     * Goes on by [step], but not past [timed], and gives the events in their order:
     * 15h the timed one, 10h a new week, 0fh a new day.
     */
    fun advance(step: Int, timed: Moment? = null): List<Int> {
        val before = day
        val events = ArrayList<Int>()
        var now = time(day, fraction) + step.toUInt().toLong()
        if (timed != null && now >= time(timed.day, timed.fraction)) {
            now = time(timed.day, timed.fraction)
            events.add(0x15)
        }
        day = (now shr 32).toInt()
        fraction = now.toInt()
        if (day != before) {
            // ORIGINAL BUG: only 16 bits of the day are divided, so a week is cut short every 65,536 days.
            if ((before and 0xFFFF) % 7 == 0) events.add(0x10)
            events.add(0x0F)
        }
        return events
    }
}

/** How far the clock goes in [ticks] of 1/50 second at the speed [rate] (DS:5709). */
fun stepOf(ticks: Int, rate: Int): Int = ticks * rate
