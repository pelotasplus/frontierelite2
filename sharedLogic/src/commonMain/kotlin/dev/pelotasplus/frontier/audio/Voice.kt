package dev.pelotasplus.frontier.audio

/** What makes sound out of writes to ports. A write counts at once; whoever writes keeps the time. */
internal interface Voice {
    fun write(port: Int, value: Int)

    /** The next sample, [Opl2.RATE] of them a second. */
    fun next(): Int
}
