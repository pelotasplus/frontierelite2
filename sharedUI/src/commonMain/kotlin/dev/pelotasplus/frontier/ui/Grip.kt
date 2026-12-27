package dev.pelotasplus.frontier.ui

import dev.pelotasplus.frontier.screens.Hands

/**
 * Which fingers hold which buttons. One that goes down on a button is that button's until it comes up, wherever it goes. [press] and
 * [release] are the keyboard's; [again] writes a key once more.
 */
internal class Grip(private val press: (PadKey) -> Unit, private val release: (PadKey) -> Unit, private val again: (Int) -> Unit) {
    /** [key] is null once it is let go. */
    private class Finger(val room: Room, var key: PadKey?) {
        var passes = 0
    }

    private val all = LinkedHashMap<Long, Finger>()

    fun has(id: Long) = id in all
    val pressed: Set<PadKey> get() = all.values.mapNotNullTo(HashSet()) { it.key }
    private fun isDown(key: PadKey) = all.values.any { it.key == key }

    fun down(id: Long, on: Placed) {
        val isNew = !isDown(on.key)
        all[id] = Finger(on.room, on.key)
        if (isNew) press(on.key)
    }

    /** [slack] is how far beside its button a finger may go and still hold it. */
    fun move(id: Long, x: Float, y: Float, slack: Float) {
        val finger = all[id] ?: return
        if (!finger.room.holds(x, y, slack)) letGo(finger)
    }

    fun up(id: Long) {
        all[id]?.let(::letGo)
        all.remove(id)
    }

    /** What these fingers do from now on is for nobody. */
    fun cancel() {
        all.values.forEach(::letGo)
        all.clear()
    }

    private fun letGo(finger: Finger) {
        val key = finger.key ?: return
        finger.key = null
        if (!isDown(key)) release(key)
    }

    /** Before each pass of the game: another screen may have other buttons. */
    fun pass(hands: Hands) {
        val there = keysOf(hands)
        for (finger in all.values) {
            val key = finger.key ?: continue
            if (key !in there) letGo(finger)
            else if (key.isRepeated && ++finger.passes >= FIRST_AGAIN && (finger.passes - FIRST_AGAIN) % EACH == 0) key.code?.let(again)
        }
    }

    private companion object {
        /** As a held button of the mouse: half a second, and then as fast as a hand could tap. */
        const val FIRST_AGAIN = 13
        const val EACH = 2
    }
}
