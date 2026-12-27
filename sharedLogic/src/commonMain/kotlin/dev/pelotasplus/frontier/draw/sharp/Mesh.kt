package dev.pelotasplus.frontier.draw.sharp

/**
 * One picture in triangles, to be painted in their order: [places] holds x and y of each corner in points of the original,
 * 0 to 320 and 0 to 168. A plain triangle has the number of its colour in [shades]; of the others [sheetPlaces] tells which
 * part of the [sheet] lies on them. Nobody changes it once it is made.
 */
class Mesh internal constructor(val places: FloatArray, val shades: ByteArray, val sheetPlaces: FloatArray, val sheet: Sheet) {
    /** How many corners, three to a triangle. */
    val count get() = shades.size

    /** Whether the [corner] is one of a plain triangle: it points at the white texels of the sheet. */
    fun isPlain(corner: Int) = sheetPlaces[2 * corner] < Sheet.WHITE && sheetPlaces[2 * corner + 1] < Sheet.WHITE
}

/**
 * The pictures that lie on surfaces, in the numbers of their colours. The first [WHITE] x [WHITE] texels stay free: who makes a
 * picture of the sheet paints them white, so that plain triangles keep the colour of their corners. A number can not say so,
 * for all 256 are colours.
 */
class Sheet internal constructor(val wide: Int, val high: Int, val shades: ByteArray) {
    companion object {
        const val WHITE = 4
        const val WIDE = 512
        internal val EMPTY = Sheet(WIDE, WHITE, ByteArray(WIDE * WHITE))
    }
}

/** A mesh in the making. */
internal class Weaver {
    private var places = FloatArray(6 * 1024)
    private var shades = ByteArray(3 * 1024)
    private var sheetPlaces = FloatArray(6 * 1024)
    private var count = 0

    private fun corner(x: Double, y: Double, shade: Int, u: Float, v: Float) {
        if (count == shades.size) {
            places = places.copyOf(2 * places.size)
            shades = shades.copyOf(2 * shades.size)
            sheetPlaces = sheetPlaces.copyOf(2 * sheetPlaces.size)
        }
        places[2 * count] = x.toFloat()
        places[2 * count + 1] = y.toFloat()
        sheetPlaces[2 * count] = u
        sheetPlaces[2 * count + 1] = v
        shades[count++] = shade.toByte()
    }

    fun plain(ax: Double, ay: Double, bx: Double, by: Double, cx: Double, cy: Double, shade: Int) {
        corner(ax, ay, shade, PLAIN, PLAIN)
        corner(bx, by, shade, PLAIN, PLAIN)
        corner(cx, cy, shade, PLAIN, PLAIN)
    }

    /** Four corners that go around. */
    fun plain(ax: Double, ay: Double, bx: Double, by: Double, cx: Double, cy: Double, dx: Double, dy: Double, shade: Int) {
        plain(ax, ay, bx, by, cx, cy, shade)
        plain(ax, ay, cx, cy, dx, dy, shade)
    }

    /** A surface without a dent, cut to the view already. */
    fun plain(flat: Flat, shade: Int) {
        for (i in 2..<flat.count) plain(flat.x[0], flat.y[0], flat.x[i - 1], flat.y[i - 1], flat.x[i], flat.y[i], shade)
    }

    /** The same with a picture; its places are those in the sheet. */
    fun textured(flat: Flat) {
        for (i in 2..<flat.count) for (k in intArrayOf(0, i - 1, i)) corner(flat.x[k], flat.y[k], 0, flat.u[k].toFloat(), flat.v[k].toFloat())
    }

    /** What was made since it was made, and an empty one again. */
    fun done(sheet: Sheet) = Mesh(places.copyOf(2 * count), shades.copyOf(count), sheetPlaces.copyOf(2 * count), sheet).also { count = 0 }

    private companion object {
        const val PLAIN = 2f
    }
}
