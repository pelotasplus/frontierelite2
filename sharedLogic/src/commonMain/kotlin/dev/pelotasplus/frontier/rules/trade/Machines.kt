package dev.pelotasplus.frontier.rules.trade

import dev.pelotasplus.frontier.rules.Listed
import dev.pelotasplus.frontier.rules.State

/** The mining machines as they are bought and sold (el2m17). UNTIL STEP 6: none of them works. */
class Machines(private val state: State) {
    /** DS:518f: how many there are, those that stand somewhere too. */
    internal var count by state.data.u16(0x518F)

    /** Entry 7, AX 2. The desk asks for room in the list first. */
    fun buy() {
        val at = count
        count = at + 1
        state.notes.machinesAboard++
        state.world.data.fill(0, LIST + SIZE * at, LIST + SIZE * at + 4)
    }

    /**
     * el2m17:09fa, the first that stands nowhere. ORIGINAL BUG, 0a02: the first that moves down in the list loses the lowest byte of
     * its star's number, and then stands at another star.
     */
    fun sell(): Boolean {
        val data = state.world.data
        val at = (0..<count.toShort()).firstOrNull { n -> (0..3).all { data[LIST + SIZE * n + it] == 0.toByte() } } ?: return false
        for (n in at..<count - 1) {
            val here = LIST + SIZE * n
            data.copyInto(data, here + 1, here + SIZE + 1, here + 2 * SIZE + 1)
        }
        count--
        state.notes.machinesAboard--
        return true
    }

    /** el2m17:0a24: those on board stay behind. The original hangs when one of them is not in the list. */
    fun noneLeft() {
        while (state.notes.machinesAboard != 0) if (!sell()) return
    }

    /** One of them, 0 to 9, to be read. */
    internal operator fun get(n: Int) = Listed(state.world.data, LIST + SIZE * n)

    companion object {
        const val MOST = 10
        /** What it does, the first of these texts, and where a machine says which. */
        const val DOING = 0xA202
        const val WHICH = 0x1F
        const val NAME = 0x20
        private const val LIST = 0x5193
        private const val SIZE = 0x34
    }
}
