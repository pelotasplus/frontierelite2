package dev.pelotasplus.frontier

import dev.pelotasplus.frontier.galaxy.Body
import dev.pelotasplus.frontier.galaxy.Leftovers
import dev.pelotasplus.frontier.galaxy.Origin
import dev.pelotasplus.frontier.galaxy.StarNumber
import dev.pelotasplus.frontier.galaxy.StarSystem
import dev.pelotasplus.frontier.galaxy.SystemBuilder
import dev.pelotasplus.frontier.galaxy.SystemPages
import dev.pelotasplus.frontier.galaxy.Systems
import dev.pelotasplus.frontier.numbers.Num
import dev.pelotasplus.frontier.texts.Font
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import org.junit.Test

@OptIn(ExperimentalStdlibApi::class)
class SystemsTest {
    private val builder = SystemBuilder(Original.program, World.numbers, World.names)
    private val systems = Systems(World.galaxy, builder)

    /** The first difference by body and byte, or null. */
    private fun difference(want: ByteArray, got: ByteArray): String? =
        want.indices.firstOrNull { want[it] != got[it] }?.let { "body ${it / 64 + 1} byte ${(it % 64).toString(16)}: ${got[it]} is not ${want[it]}" }

    @Test fun everyRecordedSystem() {
        val cases = Reference.cases("systems")
        for (case in cases) {
            val from = Origin(StarNumber(case.bits("number")), case.bits("seed"), case.bits("mass"), case.int("population"), case.int("companions"), case.getValue("name").bytes)
            val old = Leftovers(case.getValue("old_list").bytes, case.getValue("old_state").bytes, case.int("axis"), case.int("tilt"))
            val made = builder.build(from, old)
            assertNull(difference(case.getValue("list").bytes, made.list), case.text("number"))
            assertEquals(case.text("state"), made.state.toHexString(), case.text("number"))
        }
        assertEquals(360, cases.size)
    }

    private fun same(row: JsonObject, body: Body) {
        fun num(name: String) = row.list(name).let { Num(it[0].int, it[1].int) }
        val want = listOf(
            row.text("name"), row.text("seed"), row.text("bytes"), num("mass"), num("axis"), num("period"), row.int("parent"), row.int("type"), row.int("model"),
            row.int("phase"), row.int("tilt"), row.int("eccentricity"), row.int("temperature"), row.bits("light"),
        )
        val got = listOf(
            body.name.toString(Charsets.ISO_8859_1), body.seed.toUInt().toString(16).padStart(8, '0'), body.bytes.toHexString(), body.mass, body.axis, body.period, body.parent, body.type, body.model,
            body.phase, body.tilt, body.eccentricity, body.temperature, body.light,
        )
        assertEquals(want, got)
    }

    @Test fun everyExportedSystem() {
        val export = Original.export("systems")
        var bodies = 0
        var without = 0
        for (list in listOf("hand_made", "named", "known")) for (row in export.list(list).map { it.obj }) {
            val number = row.text("number").toUInt(16).toInt()
            if (row.getValue("bodies") == JsonNull) {
                without++
                continue
            }
            val system = if (list == "hand_made") systems.handMade(number) else systems.at(StarNumber(number))!!
            val rows = row.list("bodies").map { it.obj }
            assertEquals(rows.size, system.bodies.size, row.text("number"))
            for ((said, body) in rows.zip(system.bodies)) same(said, body)
            bodies += rows.size
        }
        println("$bodies bodies, $without rows without")
        assertEquals(453, listOf("hand_made", "named", "known").sumOf { export.list(it).size })
        assertEquals(4, without)
    }

    @Test fun twoThousandMore() {
        val cases = Reference.cases("systems-more")
        for (case in cases) {
            val made = systems.at(StarNumber(case.bits("number")))!!
            assertEquals(case.int("count"), made.bodies.size, case.text("number"))
            assertNull(difference(case.getValue("list").bytes.copyOf(4480), made.list), case.text("number"))
            assertEquals(case.text("state"), made.state.toHexString(), case.text("number"))
        }
        assertEquals(listOf(63, 63, 62, 62), cases.takeLast(4).map { systems.at(StarNumber(it.bits("number")))!!.bodies.size })
    }

    @Test fun everyPageOfASystem() {
        val pages = SystemPages(World.texts, World.numbers, Font(Original.program))
        for (case in Reference.cases("pages-system")) said(case, pages.body(systems.at(StarNumber(case.bits("number")))!!, case.int("code") - 0x80))
    }

    private fun sound(system: StarSystem) {
        assertTrue(system.bodies.size in 1..63)
        for ((i, body) in system.bodies.withIndex()) assertTrue(body.parent in 0..i, "body ${i + 1} goes around ${body.parent}")
    }

    @Test(timeout = 60_000) fun endlessStarsEnd() {
        for (case in Reference.cases("endless")) {
            val start = System.nanoTime()
            sound(systems.at(StarNumber(case.bits("number")))!!)
            assertTrue(System.nanoTime() - start < 1_000_000_000, "$case")
        }
        assertEquals(3, systems.at(StarNumber(0xAA05C586.toInt()))!!.bodies.size)
        assertEquals(0x3C, systems.at(StarNumber(0xABCDA180.toInt()))!!.bodies.first().type)
    }

    @Test fun noSystemWithoutAStar() {
        assertNull(systems.at(StarNumber(0)))
        assertNull(systems.at(StarNumber(0xA925C63F.toInt())))
    }
}
