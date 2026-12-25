package dev.pelotasplus.frontier

import dev.pelotasplus.frontier.draw.Colours
import dev.pelotasplus.frontier.draw.Palettes
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals

class ColoursTest {
    @Test fun everyRecordedColour() {
        for (case in Reference.stream("colours")) {
            val colours = Colours()
            colours.load(case.bytes("before"))
            assertContentEquals(case.bytes("before"), colours.state(), case.name)
            if (case.has("asks")) {
                colours.free()
                for ((colour, entry) in case.list("asks").map { it.numbers() }.map { it[0] to it[1] }) assertEquals(entry, colours.ask(colour), "${case.name}: colour ${colour.toString(16)}")
            }
            colours.settle()
            assertContentEquals(case.bytes("after"), colours.state(), case.name)
            if (!case.has("shades")) continue
            // A few calls come with an entry far outside the table: the original reads its own code there, and nothing of it is seen.
            val asked = case.list("shades").map { it.numbers() }.filter { it[0] < 255 }
            assertEquals(true, asked.size > 10 && case.list("shades").size - asked.size < 5, case.name)
            for ((entry, shade) in asked.map { it[0] to it[1] }) assertEquals(shade, colours.shade(entry), "${case.name}: entry $entry")
            val palette = case.bytes("palette")
            val ours = colours.palette(Palettes(Original.program).fixed).rgb
            for (n in colours.given()) assertEquals(palette.slice(3 * n..3 * n + 2), ours.slice(3 * n..3 * n + 2), "${case.name}: shade $n")
        }
    }
}
