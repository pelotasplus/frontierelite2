package dev.pelotasplus.frontier.draw.model

/** What the words of step 1f say of a ball. A row of colours has four of them. */
internal class BallData(
    val radius: Int, val middle: Int, val colours: IntArray, val chooser: Int, val choices: List<IntArray>, val more: IntArray?, val sky: Int,
    val air: List<Air>, val borders: List<Border>,
) {
    val hasNight get() = colours[0] and 0x8000 != 0
    /** Only four colours: its days and nights are shades of them. */
    val hasFour get() = colours[0] and 0x4000 != 0
    val hasCaps get() = colours[0] and 0x2000 != 0

    class Air(val size: Int, val colour: Int)

    sealed class Border

    /** A coast through [points], three numbers each. The [hints] are places inside it, with a size each. */
    class Land(val colour: Int, val level: Int, val hints: List<IntArray>, val points: List<IntArray>) : Border()
    class Cap(val flags: Int, val point: IntArray, val angle: Int) : Border()

    private class Reader(private val words: IntArray) {
        var at = 2
        val size = 2 * words.size

        fun byte(): Int {
            if (at >= size) throw Damaged("a planet's data has no end")
            return (words[at shr 1] shr (8 * (at++ and 1))).toByte().toInt()
        }

        fun word(): Int = (byte() and 0xFF) or (byte() and 0xFF shl 8)
        fun row() = IntArray(4) { word() }
        fun bytes(n: Int) = IntArray(n) { byte() }
        fun zeroNext() = at >= size || words[at shr 1] shr (8 * (at and 1)) and 0xFF == 0
    }

    companion object {
        private const val CHOICE = 0x1000

        fun read(words: IntArray): BallData {
            val r = Reader(words)
            val radius = r.word()
            val middle = r.word()
            val colours = r.row()
            var chooser = -1
            var choices = emptyList<IntArray>()
            var more: IntArray? = null
            if (colours[0] and CHOICE != 0) {
                chooser = r.word()
                choices = List(7) { r.row() }
            } else if (colours[0] and 0x4000 == 0) more = r.row()
            val sky = r.word()
            val air = ArrayList<Air>()
            while (sky != 0) {
                val size = r.word()
                if (size == 0) break
                air += Air(size, r.word())
            }
            val borders = ArrayList<Border>()
            while (true) {
                val first = r.byte()
                if (first == 0) break
                borders += if (first < 0) Cap(first, r.bytes(3), r.byte() and 0xFF) else land(first, r)
            }
            return BallData(radius, middle, colours, chooser, choices, more, sky, air, borders)
        }

        private fun land(colour: Int, r: Reader): Land {
            val level = r.byte()
            val hints = ArrayList<IntArray>()
            val points = ArrayList<IntArray>()
            var x = r.byte()
            while (true) {
                val point = intArrayOf(x, r.byte(), r.byte(), 0)
                if (points.isEmpty() && r.zeroNext()) {
                    r.byte()
                    point[3] = r.byte()
                    hints += point
                    x = r.byte()
                    continue
                }
                points += point
                x = r.byte()
                if (x == 0) return Land(colour, level, hints, points)
            }
        }
    }
}
