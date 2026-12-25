package dev.pelotasplus.frontier

import dev.pelotasplus.frontier.texts.Argument
import dev.pelotasplus.frontier.texts.BadText
import dev.pelotasplus.frontier.texts.Cargo
import dev.pelotasplus.frontier.texts.Names
import dev.pelotasplus.frontier.texts.Texts
import dev.pelotasplus.frontier.texts.Values
import dev.pelotasplus.frontier.texts.plain
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue
import kotlinx.serialization.json.JsonObject

class TextsTest {
    private val names by lazy { Names(Original.program) }
    private val texts by lazy { Texts(Original.program, names) }

    @Test fun everyStoredText() {
        val rows = Original.export("texts").list("texts").map { it.obj }
        val numbers = HashSet<Int>()
        for (row in rows) {
            val bytes = row.getValue("bytes").bytes
            assertContentEquals(bytes, texts.table(row.text("table"))[row.int("index")], row.toString())
            assertEquals(row.text("text"), plain(bytes))
            for (number in row.list("numbers").map { it.toString().trim('"').toInt(16) }) {
                assertContentEquals(bytes, texts.raw(number), number.toString(16))
                numbers.add(number)
            }
        }
        assertEquals(1439, rows.size)
        assertEquals(394, rows.count { it.list("numbers").isEmpty() })
        assertEquals((numbers + (0x4000..0x406E)).sorted(), texts.numbers)
    }

    @Test fun theWordsOnModels() {
        for (case in Reference.cases("of-models")) {
            assertContentEquals(case.getValue("text").bytes, texts.raw(case.int("number"), case.text("opening") == "true"), "$case")
        }
    }

    private fun values(said: JsonObject): Values {
        fun number(name: String) = said[name]?.bits
        fun argument(name: String): Argument? {
            val text = said["${name}_text"]?.bytes
            return if (text == null && name !in said) null else Argument(number(name) ?: 0, text)
        }
        return Values(
            number("a"), number("b"), number("c"), argument("d"), argument("e"), number("today"), number("star_y"), number("star_n"),
            said["amounts"]?.let { Cargo(IntArray(31) { i -> said.list("amounts")[i].int }, said.getValue("hidden").bytes) }, number("registers"),
        )
    }

    @Test fun everyTextTheGameMade() {
        for (case in Reference.cases("said")) {
            val made = case.list("items").map { it.obj }.fold(ByteArray(0)) { all, item ->
                val number = item.int("number")
                all + texts.fill(byteArrayOf(0x7C, -1, (number shr 8).toByte(), number.toByte()), values(item.getValue("values").obj))
            }
            assertEquals(plain(case.getValue("made").bytes), plain(made), case.text("trace"))
            assertContentEquals(case.getValue("made").bytes, made)
        }
    }

    @Test fun everyName() {
        for (case in Reference.cases("named")) {
            val got = if ("star" in case) case.list("star").map { it.int }.let { (x, y, n) -> names.star(x, y, n) } else names.of(case.int("kind"), case.bits("seed"))
            assertEquals(plain(case.getValue("name").bytes), plain(got), "$case")
        }
    }

    @Test fun everyDayOfFourYears() {
        for (case in Reference.cases("dated")) {
            val day = case.bits("day")
            assertEquals(plain(case.getValue("date").bytes), plain(texts.expand(0x3029, Values(today = day))), "$case")
            assertEquals(plain(case.getValue("short").bytes), plain(texts.expand(0x3028, Values(c = day))), "$case")
        }
    }

    @Test fun everyLineEnd() {
        for (case in Reference.cases("wrapped")) {
            assertContentEquals(case.getValue("lines").bytes, texts.wrap(case.getValue("text").bytes, case.int("width")), "$case")
        }
    }

    @Test fun whatCannotBeMadeIsSaid() {
        for (number in listOf(0x0002, 0x3001, 0x3016, 0x3018, 0x3026, 0x406F, 0x8400, 0x8506, 0x85FE, 0x85FF, 0x8E1F, 0x9200, 0xFFFF, -1)) {
            assertFailsWith<BadText>(number.toString(16)) { texts.expand(number) }
        }
        assertFailsWith<BadText> { texts.expand(0x9218, Values(d = Argument(1))).also { texts.raw(0x9218) } }
        // DS:07c0 as a text's number, and that text names DS:07c0 again.
        val endless = assertFailsWith<BadText> { texts.expand(0x3018, Values(a = 0x3018)) }
        assertTrue("levels" in endless.message!!, endless.message)
        assertEquals(0, texts.expand(0x3000).size)
    }
}
