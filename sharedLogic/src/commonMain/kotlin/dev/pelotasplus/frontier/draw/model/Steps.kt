package dev.pelotasplus.frontier.draw.model

import dev.pelotasplus.frontier.data.Bytes

/** One step of a model's program: its first word holds the kind in five bits. [next] is the index of the step that a skip goes to, or -1. */
class Step(val at: Int, val words: IntArray, val next: Int) {
    val op: Int get() = words[0] and 31
}

/** Words of each kind of step, where that is always the same. */
private val SIZES = intArrayOf(1, 3, 2, 3, 4, 2, 1, 3, 4, 3, 4, 2, 2, 2, 2, 1, 4, 6, 2, 2, 2, 1, 4, 3, 2, 1, 2, 3, 2, 2, 1, 3)
private val SKIPS = setOf(0x0B, 0x0C, 0x13, 0x14, 0x17)
/** Words that follow each kind of piece of an outline. */
internal val PIECES = intArrayOf(0, 2, 1, 0, 1, 0, 1)

private fun length(data: Bytes, at: Int): Int {
    val first = data.u16(at)
    val op = first and 31
    var count = SIZES[op]
    fun word(i: Int) = data.u16(at + 2 * i)
    when (op) {
        0x05 -> while (true) {
            val kind = word(count++) shr 9 and 7
            require(kind < PIECES.size) { "An outline without an end at ${at.toString(16)}" }
            count += PIECES[kind]
            if (kind == 0) return count
        }
        0x06 -> {
            val value = first shr 5
            if (value == 0x7FD) return 2
            if (value < 0x7FD && value and 0x700 == 0x700) return 2
            if (value < 0x7FD && value and 0x100 != 0) {
                while (word(count) and 0x8000 != 0) count++
                return count + 1
            }
        }
        0x18 -> {
            while (word(count) and 0xFF != 0x7F && word(count) shr 8 != 0x7F) count++
            return count + 1
        }
        0x0E, 0x1B -> if (word(1) and 0x8000 != 0) return count + 2
        0x1A -> if (word(1) shr 8 != 0) return count + 7
        0x1F -> return count + (first shr 5)
    }
    return count
}

/** The steps from [from] to the end of the program. */
internal fun readSteps(data: Bytes, from: Int, model: Int): List<Step> {
    val places = ArrayList<Int>()
    val words = ArrayList<IntArray>()
    val targets = ArrayList<Int>()
    var at = from
    var farthest = -1
    while (true) {
        val count = length(data, at)
        val these = IntArray(count) { data.u16(at + 2 * it) }
        val op = these[0] and 31
        places += at - model
        words += these
        at += 2 * count
        val target = if (op in SKIPS) at + (these[0] shr 4 and 0xFFE) else -1
        targets += target
        farthest = maxOf(farthest, target)
        if (op == 0 && farthest < at) break
    }
    return places.indices.map { i ->
        val next = if (targets[i] < 0) -1 else places.binarySearch(targets[i] - model)
        require(targets[i] < 0 || next >= 0) { "The skip at ${places[i].toString(16)} lands inside a step" }
        Step(places[i], words[i], next)
    }
}
