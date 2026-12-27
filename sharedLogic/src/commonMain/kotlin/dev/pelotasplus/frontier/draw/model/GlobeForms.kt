package dev.pelotasplus.frontier.draw.model

import dev.pelotasplus.frontier.draw.paint.Form

/** A planet: its [middle] before the camera, what [Limb] found of its outline, how it is turned, the light, the seeds of its coasts and how much detail there is to be. */
internal class Globe(
    val middle: IntArray, val limb: Limb, val ball: BallData, val axes: IntArray, val sun: IntArray, val seedA: Int, val seedB: Int, val detail: IntArray,
) : Form()

/** A layer of air over the horizon of the [globe], from [outer] down to [inner]: how far they are from the point behind, [HORIZON] for the horizon itself. */
internal class Air(val globe: Globe, val outer: Long, val inner: Long) : Form() {
    companion object {
        const val HORIZON = 1L shl 28
    }
}
