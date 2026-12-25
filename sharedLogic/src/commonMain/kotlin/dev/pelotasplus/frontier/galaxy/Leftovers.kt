package dev.pelotasplus.frontier.galaxy

/**
 * What lay in the memory of the original before it was given a value. The app has none of it, so there all of it is 0;
 * tests give what the recording had.
 *
 * The maker of systems writes only a part of each body, and reads places it did not write: [list] and [state]. [axis] is
 * DS:07ca, [tilt] the word 3eh bytes behind the last name. [frames] are for the 3D view, one for each model it draws, in
 * their order; [stack] are the bytes at stack:fa04, [filling] what the clouds are filled with.
 */
class Leftovers(
    val list: ByteArray = ByteArray(0),
    val state: ByteArray = ByteArray(0),
    val axis: Int = 0,
    val tilt: Int = 0,
    val frames: Iterator<FrameLeftovers>? = null,
    val stack: ByteArray = ByteArray(0),
    val filling: Int = 0,
) {
    companion object {
        val NONE = Leftovers()
    }
}

/**
 * What a model finds in its variables and in the turn it did not set: [values] are variables 1 to 7, or 3 to 6 of a model in
 * a model. Only that one also has [eye], [scale] and [light], main:75fb.
 */
class FrameLeftovers(
    val values: IntArray, val secondAxes: IntArray, val mirrored: Int, val eye: IntArray? = null, val scale: Int = 0, val light: IntArray? = null,
)
