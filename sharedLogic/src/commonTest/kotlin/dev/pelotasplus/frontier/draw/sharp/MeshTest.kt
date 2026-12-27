package dev.pelotasplus.frontier.draw.sharp

import dev.pelotasplus.frontier.Made
import dev.pelotasplus.frontier.draw.Colours
import dev.pelotasplus.frontier.draw.Picture
import dev.pelotasplus.frontier.draw.paint.*
import dev.pelotasplus.frontier.texts.Font
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Single things, with places worked out by hand. */
class MeshTest {
    private val picture = Picture(0, false, false, 64, 64, 0, 0, ByteArray(4096) { (it % 8).toByte() })
    private val painter = SharpPainter(Made.program, Art(ByteArray(0x2A0), List(3) { Picture(it, false, false, 64, 64, 0, 0, picture.pixels) }), Font(Made.program))
    private val colours = Colours()

    private fun places(vararg p: Int) = LongArray(p.size) { p[it].toLong() shl Form.FINER }

    private fun paint(rows: Int = 1200, vararg items: Item): Mesh {
        val list = DrawList()
        for ((i, item) in items.withIndex()) list.put(100 - i, 4, item)
        return painter.paint(list, colours, rows)
    }

    private fun Item.of(form: Form) = also { it.form = form }
    private fun square(x: Int, size: Int, entry: Int) = Item.Quad(IntArray(8), entry).of(Corners(places(x, -size, 256, x, size, 256, x + 2 * size, size, 256, x + 2 * size, -size, 256)))

    /** The first 16 entries are greys that have their numbers always. */
    private fun shade(entry: Int) = colours.shade(entry)

    @Test fun theLastOneLiesOnTop() {
        val got = Areas(paint(1200, square(-10, 20, 3), square(0, 20, 5)))
        assertEquals(listOf(shade(3), shade(5), shade(5)), listOf(got.at(155.0, 84.0), got.at(165.0, 84.0), got.at(195.0, 84.0)))
        val group = Item.Group(listOf(square(0, 20, 5), square(-10, 20, 3)))
        assertEquals(shade(3), Areas(paint(1200, group)).at(165.0, 84.0))
        val tree = Tree().also { it.insert(5, square(0, 20, 5)); it.insert(9, square(-10, 20, 3)) }
        assertEquals(shade(5), Areas(paint(1200, square(-30, 80, 2), Item.Branch(tree))).at(165.0, 84.0))
    }

    @Test fun aDiscWithoutASizeIsOnePoint() {
        val got = Areas(paint(1200, Item.Disc(9, 9, 0, 4).of(Round(places(0, 0, 0x4000), 0, 0x4000, false, null))))
        assertTrue(got.of(shade(4)) in 0.7..1.0, "${got.of(shade(4))}")
        val x = got.corners.map { it.first }
        assertEquals(1.0, x.max() - x.min(), 0.01)
    }

    @Test fun aLargeDiscIsRound() {
        val got = Areas(paint(1200, Item.Disc(9, 9, 100, 4).of(Round(places(0, 0, 0x4000), 100 * 64, 0x4000, false, null))))
        assertEquals(kotlin.math.PI * 2500, got.of(shade(4)), 10.0)
        for ((x, y) in got.corners) assertEquals(50.0, hypot(x - 159, y - 84), 0.001)
    }

    /** ORIGINAL BUG: a disc of 3f0h points or more is not drawn at all. */
    @Test fun aDiscCanBeTooLarge() {
        fun disc(size: Int) = paint(1200, Item.Disc(9, 9, size, 4).of(Round(places(0, 0, 0x4000), size * 64, 0x4000, false, null))).count
        assertTrue(disc(0x3EF) > 0)
        assertEquals(0, disc(0x3F0))
    }

    @Test fun linesAreHalfAPointWide() {
        fun wide(rows: Int) = Areas(paint(rows, Item.Line(0, 0, 0, 0, 6).of(Corners(places(-100, 0, 256, 100, 0, 256))))).let { got ->
            val y = got.corners.map { it.second }
            assertEquals(84.5, (y.max() + y.min()) / 2, 1e-4)
            y.max() - y.min()
        }
        assertEquals(0.5, wide(1200), 1e-4)
        assertEquals(1.0, wide(200), 1e-4)
        assertEquals(200.0 / 300, wide(300), 1e-4)
    }

    /** The original gives each row of a surface one point at least, so a gap between two doors does not come and go as the window or we move. */
    @Test fun anUprightSurfaceIsNeverThinnerThanAPixel() {
        fun thin(vararg p: Int) = Item.Quad(IntArray(8), 3).of(Corners(places(*p)))
        fun size(mesh: Mesh, k: Int) = mesh.places.filterIndexed { i, _ -> i % 2 == k }.let { it.max() - it.min() }
        for (rows in listOf(200, 480, 1200)) {
            val pixel = 240f / rows
            val upright = paint(rows, thin(0, -400, 4096, 1, -400, 4096, 1, 400, 4096, 0, 400, 4096))
            assertTrue(size(upright, 0) in pixel * 0.99f..pixel * 1.5f && size(upright, 1) in 50f..51.1f, "$rows: ${size(upright, 0)} by ${size(upright, 1)}")
            val lying = paint(rows, thin(-400, 0, 4096, -400, 1, 4096, 400, 1, 4096, 400, 0, 4096))
            assertEquals(1f / 16, size(lying, 1), 0.001f, "one that lies is as it is")
        }
    }

    /** A window is 4 wide and 3 high, so one of its pixels is 1.2 times as wide as high when both are counted in points: what is upright must not fall between two. */
    @Test fun whatIsUprightIsAPixelWide() {
        fun wide(rows: Int, item: Item) = paint(rows, item).places.filterIndexed { i, _ -> i % 2 == 0 }.let { it.max() - it.min() }
        for (rows in listOf(200, 300, 960, 1500)) {
            val column = 320f / (rows * 4 / 3f)
            assertTrue(wide(rows, Item.Quad(IntArray(8), 3).of(Corners(places(0, -400, 4096, 0, -400, 4096, 0, 400, 4096, 0, 400, 4096)))) >= column * 0.999f, "a surface, $rows")
            assertTrue(wide(rows, Item.Line(0, 0, 0, 0, 6).of(Corners(places(0, -400, 4096, 0, 400, 4096)))) >= column * 0.999f, "a line, $rows")
        }
    }

    /** It begins where it comes into the view, 40h before us: here 10 below the middle. */
    @Test fun aLineFromBehindTheEye() {
        for (isTurned in listOf(false, true)) {
            val ends = if (isTurned) places(0, -20, 192, 0, 0, -64) else places(0, 0, -64, 0, -20, 192)
            val y = Areas(paint(1200, Item.Line(0, 0, 0, 0, 6).of(Corners(ends)))).corners.map { it.second }
            assertEquals(84.5 + 20, y.min(), 0.01)
            assertEquals(84.5 + 40, y.max(), 0.01)
        }
    }

    /** With a dent it is not cut from its first corner on. */
    @Test fun aSurfaceWithADent() {
        val got = Areas(paint(1200, Item.Quad(IntArray(8), 3).of(Corners(places(-40, 40, 256, 0, 20, 256, 40, 40, 256, 0, -40, 256)))))
        assertEquals(80.0 * 80 / 2 - 80 * 20 / 2, got.of(shade(3)), 0.01)
        assertEquals(-1, got.at(159.5, 84.5 - 30))
        assertEquals(shade(3), got.at(159.5, 84.5))
    }

    /** ORIGINAL BUG: when all of a side is in the light its share has no room, and the whole tube gets the first colour. */
    @Test fun aTubeInOneLight() {
        fun tube(isWhole: Boolean) = Item.Outlined(Path().also { it.fill(3); it.fill(5) })
            .of(Tube(places(-60, 0, 1024), places(60, 0, 1024), intArrayOf(0x7FFF, 0, 0), 20, 20, intArrayOf(0, 0x7FFF, 0), 0, isWhole))
        val parted = Areas(paint(1200, tube(false)))
        val whole = Areas(paint(1200, tube(true)))
        val both = parted.of(shade(3)) + parted.of(shade(5))
        assertTrue(parted.of(shade(3)) > both / 4 && parted.of(shade(5)) > both / 4, "$both")
        assertEquals(both, whole.of(shade(3)), 0.1)
        assertEquals(0.0, whole.of(shade(5)))
    }

    @Test fun nothingIsNoCorner() = assertEquals(0, paint().count)

    /** A thing without a form, which no list with forms has, is left out. */
    @Test fun withoutAForm() = assertEquals(0, paint(1200, Item.Quad(IntArray(8), 3), Item.Line(1, 2, 3, 4, 5), Item.Outlined(Path().also { it.fill(3) })).count)

    @Test fun aCurveWithAPointBehindTheEye() {
        val far = Item.Curve(intArrayOf(100, 80, 110, 60, -32766, -32766, 200, 80), 7).of(Corners(places(-60, 0, 256, -50, 20, 256, 0, 0, -3, 40, 0, 256)))
        val mesh = paint(1200, far)
        assertTrue(mesh.count > 0 && mesh.places.all { it.isFinite() })
        assertTrue(mesh.places.withIndex().all { (i, v) -> v in 0f..(if (i % 2 == 0) 320f else 168f) })
    }

    /** Where in its picture a place on the screen is, by the triangle over it. */
    private fun texel(mesh: Mesh, x: Double, y: Double): Pair<Double, Double> {
        for (a in 0..<mesh.count step 3) {
            fun px(i: Int) = mesh.places[2 * (a + i)].toDouble()
            fun py(i: Int) = mesh.places[2 * (a + i) + 1].toDouble()
            val all = (px(1) - px(0)) * (py(2) - py(0)) - (px(2) - px(0)) * (py(1) - py(0))
            val one = ((x - px(0)) * (py(2) - py(0)) - (px(2) - px(0)) * (y - py(0))) / all
            val two = ((px(1) - px(0)) * (y - py(0)) - (x - px(0)) * (py(1) - py(0))) / all
            if (one < -1e-6 || two < -1e-6 || one + two > 1 + 1e-6) continue
            fun at(k: Int) = mesh.sheetPlaces[2 * a + k].let { it + one * (mesh.sheetPlaces[2 * a + 2 + k] - it) + two * (mesh.sheetPlaces[2 * a + 4 + k] - it) }
            return at(0) - 4 to at(1)
        }
        error("nothing at $x, $y")
    }

    /** At a third and at the half of its picture, across and down, each place is seen where it is: to 1/8 of a point. */
    @Test fun aPictureLiesInPerspective() {
        // A floor below us, from near to far: a deep one and a flat one. Its corners go round from the far left.
        for ((near, far) in listOf(300 to 450, 300 to 3000, 256 to 2560)) {
            val item = Item.Textured(IntArray(8), 0, IntArray(8) { it + 1 }).of(Corners(places(-90, -60, far, 90, -60, far, 90, -60, near, -90, -60, near)))
            val mesh = paint(1200_000, item)
            assertTrue((0..<mesh.count).none { mesh.isPlain(it) })
            for (across in listOf(1 / 3.0, 0.5, 0.9)) for (down in listOf(1 / 3.0, 0.5, 0.9)) {
                val z = far + (near - far) * down
                val x = 159.5 + 256 * (-90 + 180 * across) / z
                val y = 84.5 + 256 * 60 / z
                val (u, v) = texel(mesh, x, y)
                // Where the place in the picture that lies there belongs.
                val trueZ = far + (near - far) * v / 64
                val away = hypot(159.5 + 256 * (-90 + 180 * u / 64) / trueZ - x, 84.5 + 256 * 60 / trueZ - y)
                assertTrue(away <= 0.15, "$near to $far at $across, $down: $away")
            }
        }
    }

    @Test fun soDoesATriangle() {
        val item = Item.Textured(IntArray(6), 0, IntArray(8) { it + 1 }).of(Corners(places(-90, -60, 900, 90, -60, 900, -90, -60, 300)))
        val mesh = paint(1200, item)
        for ((across, down) in listOf(1 / 3.0 to 1 / 3.0, 0.2 to 0.5, 0.1 to 0.8)) {
            val z = 900 - 600 * down
            val (u, v) = texel(mesh, 159.5 + 256 * (-90 + 180 * across) / z, 84.5 + 256 * 60 / z)
            val trueZ = 900 - 600 * v / 64
            assertTrue(hypot(256 * (-90 + 180 * u / 64) / trueZ - 256 * (-90 + 180 * across) / z, 256 * 60 / trueZ - 256 * 60 / z) <= 0.15, "$across, $down: $u, $v")
        }
    }

    /** Bits 12 and 13 turn the picture, bit 14 mirrors it: which corner of the picture lies on the first of the surface, and on the second. */
    @Test fun aPictureTurns() {
        val places = places(-60, 60, 256, 60, 60, 256, 60, -60, 256, -60, -60, 256)
        val wanted = mapOf(0 to listOf(0 to 0, 64 to 0), 1 to listOf(64 to 0, 64 to 64), 2 to listOf(64 to 64, 0 to 64), 3 to listOf(0 to 64, 0 to 0),
            4 to listOf(0 to 0, 0 to 64), 5 to listOf(0 to 64, 64 to 64), 6 to listOf(64 to 64, 64 to 0), 7 to listOf(64 to 0, 0 to 0))
        for ((turn, corners) in wanted) {
            val mesh = paint(1200, Item.Textured(IntArray(8), turn shl 12, IntArray(8) { it + 1 }).of(Corners(places)))
            for ((n, corner) in corners.withIndex()) {
                val (u, v) = texel(mesh, 159.5 + if (n == 0) -59.99 else 59.99, 84.5 - 59.99)
                assertTrue(abs(u - corner.first) < 0.1 && abs(v - corner.second) < 0.1, "$turn: $u, $v at corner $n")
            }
        }
    }

    @Test fun aFullSheetGivesAFlatColour() {
        val many = Array(200) { n ->
            Item.Textured(IntArray(8), 0, IntArray(8) { (n shr 4 * (it and 1)) and 15 }).of(Corners(places(-60, 60, 256, 60, 60, 256, 60, -60, 256, -60, -60, 256)))
        }
        val mesh = paint(1200, *many)
        assertTrue((0..<mesh.count).any { mesh.isPlain(it) } && (0..<mesh.count).any { !mesh.isPlain(it) })
        assertTrue(mesh.sheet.high <= 1024)
    }
}
