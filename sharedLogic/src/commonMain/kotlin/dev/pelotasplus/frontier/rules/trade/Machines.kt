package dev.pelotasplus.frontier.rules.trade

import dev.pelotasplus.frontier.galaxy.SpaceObject
import dev.pelotasplus.frontier.rules.Listed
import dev.pelotasplus.frontier.rules.State
import dev.pelotasplus.frontier.rules.number

/** The list of our mining machines (el2m17): those in the hold, and those that stand somewhere. */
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

    /** el2m17:0a33: the first that stands nowhere. */
    val onBoard: Int? get() = (0..<count.toShort()).firstOrNull { this[it].i32(STAR) == 0 }

    /** el2m17:0a53: the machine that this [thing] is; not found when its slot has changed. */
    fun of(thing: SpaceObject): Int? = (0..<count.toShort()).firstOrNull { this[it].u8(OBJECT) == thing.number }

    /**
     * It goes out of the list. ORIGINAL BUG, el2m17:0a02 and 0b17: the first that moves down loses the lowest byte of its star's number, and then
     * stands at another star.
     */
    fun remove(at: Int) {
        val data = state.world.data
        for (n in at..<count - 1) {
            val here = LIST + SIZE * n
            data.copyInto(data, here + 1, here + SIZE + 1, here + 2 * SIZE + 1)
        }
        count--
    }

    /** el2m17:09fa, one that stands nowhere. */
    fun sell(): Boolean {
        remove(onBoard ?: return false)
        state.notes.machinesAboard--
        return true
    }

    /** el2m17:0a24: those on board stay behind. The original hangs when one of them is not in the list. */
    fun noneLeft() {
        while (state.notes.machinesAboard != 0) if (!sell()) return
    }

    /** One of them, 0 to 9. */
    internal operator fun get(n: Int) = Listed(state.world.data, LIST + SIZE * n)

    companion object {
        const val MOST = 10
        // The places in an entry: where it stands, what is in its hopper and in the ground, and which thing it is.
        const val STAR = 0
        const val HELD = 4
        const val LEFT = 5
        const val PLACE = 6
        const val OBJECT = 0x1E
        /** What can be in the ground: so many grades. */
        const val GRADES = 9
        const val LONGEST_NAME = 20
        /** What it does, the first of these texts, and where a machine says which. */
        const val DOING = 0xA202
        const val WHICH = 0x1F
        const val NAME = 0x20
        private const val LIST = 0x5193
        private const val SIZE = 0x34
    }
}
