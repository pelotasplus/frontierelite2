package dev.pelotasplus.frontier.draw.model

import dev.pelotasplus.frontier.draw.paint.Form

/** A planet: its [middle] before the camera, what [Limb] found of its outline, how it is turned, the light, the seeds of its coasts and how much detail there is to be. */
internal class Globe(
    val middle: IntArray, val limb: Limb, val ball: BallData, val axes: IntArray, val sun: IntArray, val seedA: Int, val seedB: Int, val detail: IntArray,
) : Form() {
    /** The borders of which the original drew anything: twice their number, and one more for the second circle of a cap; those of the night are below nought. */
    val drawn = HashSet<Int>()
}

/** A layer of air over the horizon of the [globe], from [outer] down to [inner]: how far they are from the point behind, [HORIZON] for the horizon itself. So many [layers] are between them. */
internal class Air(val globe: Globe, val outer: Long, val inner: Long, val layers: Int) : Form() {
    companion object {
        const val HORIZON = 1L shl 28
    }
}
