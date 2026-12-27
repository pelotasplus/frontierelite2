package dev.pelotasplus.frontier.draw.sharp

import kotlin.math.abs

/** The [places] of a closed coast on a ball, from its middle, in their order; the first is there again at the end. */
internal class Shore(given: List<Vec> = emptyList()) {
    private val places = ArrayList(given).also { if (given.isNotEmpty()) it += given[0] }

    fun add(at: Vec) {
        places += at
    }

    /**
     * Whether a place of the ball is to the right of this coast. We go from there straight to the middle of one part of the coast; what
     * counts is from which side we come, and how often we cross it on the way.
     */
    fun isRight(at: Vec): Boolean {
        var best = -1.0
        var goal = 0
        for (i in 0..<places.size - 1) abs(places[i].cross(places[i + 1]).dot(at)).let {
            if (it > best) {
                best = it
                goal = i
            }
        }
        val end = places[goal] + places[goal + 1]
        val way = at.cross(end)
        var isIn = places[goal].cross(places[goal + 1]).dot(at) < 0
        for (i in 0..<places.size - 1) {
            if (i == goal) continue
            val a = places[i]
            val b = places[i + 1]
            val one = way.dot(a)
            val other = way.dot(b)
            if (one < 0 == other < 0) continue
            val n = a.cross(b)
            val here = n.dot(at)
            val there = n.dot(end)
            if (here < 0 != there < 0 && one < 0 != here < 0) isIn = !isIn
        }
        return isIn
    }
}
