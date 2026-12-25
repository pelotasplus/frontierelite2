package dev.pelotasplus.frontier

import dev.pelotasplus.frontier.data.sha1
import dev.pelotasplus.frontier.draw.Framebuffer
import dev.pelotasplus.frontier.draw.Palettes
import dev.pelotasplus.frontier.draw.readPictures
import dev.pelotasplus.frontier.texts.Font
import dev.pelotasplus.frontier.texts.letters
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlinx.serialization.json.JsonNull

class PicturesTest {
    private val pictures by lazy { readPictures(Original.program.pictures) }
    private val font by lazy { Font(Original.program) }

    @Test fun everyPicture() {
        val rows = Original.export("pictures").list("pictures").map { it.obj }
        val palettes = Palettes(Original.program)
        for ((row, p) in rows.zip(pictures)) {
            val said = listOf("number", "width", "height", "dx", "dy").map { row.int(it) } + listOf(row.text("see_through"), row.text("stays_packed"), row.text("palette"))
            assertEquals(said, listOf(p.number, p.width, p.height, p.dx, p.dy, "${p.seeThrough}", "${p.staysPacked}", palettes.nameForPicture(p.number)))
            assertContentEquals(row.getValue("pixels").bytes, p.pixels, "picture ${p.number}")
        }
        assertEquals(listOf(225, 225), listOf(rows.size, pictures.size))
    }

    @Test fun everyPalette() {
        val said = Original.export("palettes")
        val palettes = Palettes(Original.program)
        assertContentEquals(said.getValue("fixed").bytes, palettes.fixed)
        val screens = said.getValue("screens").obj
        assertEquals(screens.keys, palettes.screens.keys)
        for ((name, colours) in screens) assertContentEquals(colours.bytes, palettes.screens.getValue(name), name)
        val faces = said.getValue("faces").obj
        assertEquals(faces.keys, palettes.faces.keys.map { "el2m13:" + it.toString(16).padStart(4, '0') }.toSet())
        for ((name, colours) in faces) assertContentEquals(colours.bytes, palettes.faces.getValue(name.substringAfter(':').toInt(16)), name)
        val used = pictures.associate { palettes.nameForPicture(it.number) to palettes.forPicture(it.number) }
        val kinds = said.getValue("pictures").obj
        assertEquals(kinds.keys, used.keys)
        for ((name, colours) in kinds) assertContentEquals(colours.bytes, used.getValue(name).rgb, name)
        val argb = used.getValue("fixed").argb()
        assertEquals(256, argb.size)
        assertEquals(0xFF0000AA.toInt(), argb[1])
        assertEquals(0xFF000000.toInt(), argb[200])
    }

    @Test fun everyCharacter() {
        val rows = Original.export("font").list("characters").map { it.obj }
        for (row in rows) {
            val code = row.int("code")
            assertContentEquals(row.getValue("rows").bytes, font.rows(code), "$code")
            assertEquals(row.int("step"), font.step(code), "$code")
            assertEquals(row.getValue("break_width").takeIf { it != JsonNull }?.int, font.breakWidth(code), "$code")
        }
        assertEquals(115, rows.size)
    }

    @Test fun lettersOfSevenScreens() {
        var many = 0
        for (case in Reference.cases("letters")) {
            val got = letters(case.getValue("data").bytes, case.int("x"), case.int("y"), case.int("colour"), case.getValue("inks").bytes, font, case.text("shadow") == "true")
            assertEquals(case.list("letters").map { row -> (row as kotlinx.serialization.json.JsonArray).map { it.int } }, got.map { listOf(it.code, it.x, it.y, it.colour) }, case.text("screen"))
            many += got.size
        }
        println("$many letters")
    }

    @Test fun picturesOverEveryEdge() {
        val screen = Framebuffer(ByteArray(64000) { (it * 40503 shr 8).toByte() })
        for ((i, case) in Reference.cases("pasted").withIndex()) {
            val (left, top, width, height) = case.list("clip").map { it.int }
            screen.picture(pictures[case.int("number")], case.int("x"), case.int("y"), left, top, width, height)
            assertEquals(case.text("after"), sha1(screen.pixels), "picture $i: $case")
        }
    }
}
