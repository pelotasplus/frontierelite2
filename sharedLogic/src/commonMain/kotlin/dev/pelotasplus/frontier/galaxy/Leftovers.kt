package dev.pelotasplus.frontier.galaxy

/**
 * What lay in the memory of the original before it made a system. It writes only a part of each body, and reads
 * places it did not write; with nothing given they are 0. [axis] is DS:07ca, [tilt] the word 3eh bytes behind the last name.
 */
class Leftovers(val list: ByteArray = ByteArray(0), val state: ByteArray = ByteArray(0), val axis: Int = 0, val tilt: Int = 0) {
    companion object {
        val NONE = Leftovers()
    }
}
