package dev.pelotasplus.frontier.measure

import dev.pelotasplus.frontier.numbers.Dice

/** Made-up work, as much as the heaviest recorded views have in any part: before the 3D code there is nothing else to time. */
class Load {
    private val dice = Dice()
    private val points = IntArray(3 * POINTS) { dice.jitter(3) shr 16 }
    private val turns = IntArray(18) { dice.jitter(2) shr 16 }
    private val roots = IntArray(4096) { it * 7 and 0x7FFF }
    private val seen = IntArray(3 * POINTS)
    private val rows = IntArray(ROWS_HIGH * MOST)
    private val counts = IntArray(ROWS_HIGH)
    private val pixels = ByteArray(320 * 200)
    private val colours = IntArray(256) { it * 0x10101 or (0xFF shl 24) }
    private val shown = IntArray(320 * 200)

    private class Node(val key: Int, val item: Int) {
        var far: Node? = null
        var near: Node? = null
    }

    fun pass(): Int {
        turn()
        var root: Node? = null
        repeat(THINGS) { i ->
            val node = Node(seen[3 * i + 2], i)
            root = put(root, node)
        }
        outlines(root)
        fill()
        for (i in shown.indices) shown[i] = colours[pixels[i].toInt() and 0xFF]
        return shown[12345] + shown[54321]
    }

    private fun turn() {
        for (i in 0..<POINTS) {
            var x = points[3 * i]
            var y = points[3 * i + 1]
            var z = points[3 * i + 2]
            for (k in 0..<18 step 9) {
                val a = (x * turns[k] + y * turns[k + 1] + z * turns[k + 2]) shr 15
                val b = (x * turns[k + 3] + y * turns[k + 4] + z * turns[k + 5]) shr 15
                val c = (x * turns[k + 6] + y * turns[k + 7] + z * turns[k + 8]) shr 15
                x = a; y = b; z = c
            }
            val depth = roots[(z ushr 4) and 4095] + 1
            seen[3 * i] = (x shl 8) / depth
            seen[3 * i + 1] = (y shl 8) / depth
            seen[3 * i + 2] = z
        }
    }

    private fun put(root: Node?, node: Node): Node {
        var at = root ?: return node
        while (true) {
            if (node.key > at.key) at = at.far ?: run { at.far = node; return root } else at = at.near ?: run { at.near = node; return root }
        }
    }

    /** 1,700 rows, each with a few crossings to be sorted. */
    private fun outlines(root: Node?) {
        var left = ROWS
        fun walk(node: Node?) {
            if (node == null) return
            walk(node.far)
            if (left > 0) {
                counts.fill(0)
                repeat(4) { line ->
                    var x = seen[3 * node.item] + 7919 * line shl 8
                    val slope = seen[3 * node.item + 1]
                    for (y in 0..<20) {
                        val here = (x shr 8) and 255
                        var k = counts[y]++
                        while (k > 0 && rows[y * MOST + k - 1] > here) { rows[y * MOST + k] = rows[y * MOST + k - 1]; k-- }
                        rows[y * MOST + k] = here
                        x += slope
                    }
                }
                left -= 20
            }
            walk(node.near)
        }
        walk(root)
    }

    private fun fill() {
        var done = 0
        while (done < PIXELS) {
            for (at in 0..<minOf(320 * 168, PIXELS - done)) pixels[at] = ((done + at) ushr 5).toByte()
            done += 320 * 168
        }
    }

    private companion object {
        const val POINTS = 3000
        const val THINGS = 1100
        const val ROWS = 1700
        const val PIXELS = 105_000
        const val ROWS_HIGH = 200
        const val MOST = 12
    }
}
