package dev.pelotasplus.frontier.draw.sharp

import dev.pelotasplus.frontier.draw.Picture

/** Where a picture lies in the sheet, in texels. */
internal class Slot(val x: Int, val y: Int, val wide: Int, val high: Int)

/** Lays the pictures of one mesh side by side, each once for every set of colours it is used with. */
internal class SheetMaker {
    private class Known(val number: Int, val inks: IntArray, val slot: Slot)

    private val known = ArrayList<Known>()
    private var shades = ByteArray(Sheet.WIDE * 64)
    /** The row that is being filled: where it begins, how high it is so far, and what is left of it. */
    private var shelf = 0
    private var shelfHigh = Sheet.WHITE
    private var x = Sheet.WHITE

    /** The place of [picture] in the colours [inks]; null when there is no room left. */
    fun place(picture: Picture, inks: IntArray): Slot? {
        known.firstOrNull { it.number == picture.number && it.inks.contentEquals(inks) }?.let { return it.slot }
        if (picture.width > Sheet.WIDE) return null
        val isBeside = x + picture.width <= Sheet.WIDE
        val left = if (isBeside) x else 0
        val top = if (isBeside) shelf else shelf + shelfHigh
        if (top + picture.height > HIGHEST) return null
        if (!isBeside) shelfHigh = 0
        shelf = top
        shelfHigh = maxOf(shelfHigh, picture.height)
        x = left + picture.width
        val size = Sheet.WIDE * (shelf + shelfHigh)
        if (size > shades.size) shades = shades.copyOf(minOf(maxOf(size, 2 * shades.size), Sheet.WIDE * HIGHEST))
        for (row in 0..<picture.height) for (i in 0..<picture.width) {
            shades[Sheet.WIDE * (top + row) + left + i] = inks[picture.pixels[picture.width * row + i].toInt() and 7].toByte()
        }
        return Slot(left, top, picture.width, picture.height).also { known += Known(picture.number, inks.copyOf(), it) }
    }

    /** All of it, and an empty one again. */
    fun done(): Sheet {
        val high = shelf + shelfHigh
        val sheet = if (known.isEmpty()) Sheet.EMPTY else Sheet(Sheet.WIDE, high, shades.copyOf(Sheet.WIDE * high))
        known.clear()
        shelf = 0
        shelfHigh = Sheet.WHITE
        x = Sheet.WHITE
        return sheet
    }

    companion object {
        /** Room for 128 pictures of the usual size. */
        const val HIGHEST = 1024
    }
}
