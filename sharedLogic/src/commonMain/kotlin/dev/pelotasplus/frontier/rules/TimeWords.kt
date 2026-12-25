package dev.pelotasplus.frontier.rules

/** How fast the time goes. */
class TimeWords(private val state: State) {
    /** DS:5709: how far the clock goes in a tick of the timer, 1/50 s, and as a power of two. */
    var pace by state.data.i32(0x5709)
    var paceShift by state.data.s16(0x570D)
    /** DS:4623: the same as it was chosen, for when a pause ends. */
    private var chosen by state.data.i32(0x4623)
    var chosenShift by state.data.s16(0x4627)
    /** DS:56eb: what the timer has gathered for the next step, and DS:56ef and 56f3: the step and what is gathered as if time went at its normal pace. */
    var gathered by state.data.i32(0x56EB)
    var plainStep by state.data.i32(0x56EF)
    var plainGathered by state.data.i32(0x56F3)
    /** DS:204f: how long the machine has been on, which only the question about the manual asks. It stands still in the app. */
    var sinceStart by state.data.i32(0x204F)
    /** DS:2009: how many things may be dropped when there is no room. */
    var passing by state.data.s16(0x2009)

    /** DS:1fc9: the clock when all things thought last. */
    var thoughtAt by state.data.i32(0x1FC9)
    /** DS:200d: the moment for which something is waited: the arrival of a jump, or the end of a wait in a port. */
    var due by state.data.i64(0x200D)

    /** It was made to stand still. */
    val isPaused get() = chosen == 0

    fun set(pace: Int, shift: Int) {
        chosen = pace
        chosenShift = shift
        this.pace = pace
        paceShift = shift
    }

    /** el2m10:0b4f: at the normal pace again. Yes when it was another. */
    fun normal(): Boolean {
        if (pace == NORMAL) return false
        set(NORMAL, 0)
        state.world.step = 0
        gathered = 0
        return true
    }

    companion object {
        const val NORMAL = 0x3E2
    }
}
