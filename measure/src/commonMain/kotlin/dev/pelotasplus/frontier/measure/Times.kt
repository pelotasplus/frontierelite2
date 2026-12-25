package dev.pelotasplus.frontier.measure

import kotlin.time.TimeSource

/** [work] timed [times] times after [before] times that do not count: median and slowest in microseconds. */
fun times(before: Int, times: Int, work: () -> Unit): Pair<Long, Long> {
    repeat(before) { work() }
    val all = LongArray(times) {
        val from = TimeSource.Monotonic.markNow()
        work()
        from.elapsedNow().inWholeMicroseconds
    }
    all.sort()
    return all[times / 2] to all.last()
}

fun report(name: String, took: Pair<Long, Long>) = println("$name median ${took.first} us slowest ${took.second} us")

fun trial() {
    val load = Load()
    var kept = 0
    repeat(3) { report("trial", times(200, 300) { kept += load.pass() }) }
    if (kept == 0) println("nothing was done")
}
