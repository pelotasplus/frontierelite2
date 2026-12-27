package dev.pelotasplus.frontier.game

import dev.pelotasplus.frontier.rules.State
import dev.pelotasplus.frontier.rules.files.Disk

/** What is the same in all games of one run of the program: the [disk], the switches of the preferences, the way to the files and the last of them. */
class Lasting(val disk: Disk) {
    private var kept: ByteArray? = null

    /** When a game ends. */
    fun from(state: State) {
        kept = of(state)
    }

    /** What would go from this game to the next. */
    fun of(state: State): ByteArray = PLACES.map { state.world.data.copyOfRange(it.first, it.last + 1) }.reduce(ByteArray::plus)

    /** As it was in another run of the program, for as long as [what] says yes. No: it is as before. */
    internal fun from(other: ByteArray, what: () -> Boolean): Boolean {
        if (other.size != PLACES.sumOf { it.last + 1 - it.first }) return false
        val before = kept
        kept = other
        return what().also { if (!it) kept = before }
    }

    /** When one starts. Before the first there is nothing, and what is there stays. */
    fun into(state: State) {
        val from = kept ?: return
        var at = 0
        for (place in PLACES) {
            from.copyInto(state.world.data, place.first, at, at + place.last + 1 - place.first)
            at += place.last + 1 - place.first
        }
    }

    private companion object {
        /** DS:4629, the switches; 1fd1, the detail that comes from them; 55b9, the ending of names; 5b97, the way; 5bdb, the last file; 5bf1, its size. */
        val PLACES = listOf(0x4629..0x4649, 0x1FD1..0x1FD6, 0x55B9..0x55BD, 0x5B97..0x5BF4)
    }
}
