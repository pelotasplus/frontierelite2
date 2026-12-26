package dev.pelotasplus.frontier.audio

/** What the computer has to make sound with. */
enum class Card { ADLIB, SPEAKER, NONE }

/** What a card is told in some ticks of its driver, one after the other. It never changes, so it may go to another thread. */
class Played internal constructor(val card: Card, private val writes: IntArray, private val ends: IntArray) {
    val ticks get() = ends.size

    /** Ports and values of a [tick], a value in the low byte. */
    internal fun of(tick: Int) = writes.copyOfRange(if (tick == 0) 0 else ends[tick - 1], ends[tick])
}
