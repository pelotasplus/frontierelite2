package dev.pelotasplus.frontier

import dev.pelotasplus.frontier.galaxy.Orbits
import dev.pelotasplus.frontier.galaxy.SpaceObject
import dev.pelotasplus.frontier.galaxy.StarNumber
import dev.pelotasplus.frontier.galaxy.StarSystem
import dev.pelotasplus.frontier.galaxy.SystemBuilder
import dev.pelotasplus.frontier.galaxy.Systems
import dev.pelotasplus.frontier.numbers.Moment
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject

class OrbitsTest {
    private val orbits = Orbits(Original.program, World.numbers)
    private fun moment(case: JsonObject, name: String) = case.list(name).let { Moment(it[0].bits, it[1].bits) }

    /** The first difference, or null. */
    private fun difference(want: ByteArray, got: ByteArray): String? {
        if (want.size != got.size) return "${got.size} bytes, not ${want.size}"
        return want.indices.firstOrNull { want[it] != got[it] }?.let { "byte ${it.toString(16)}: ${got[it]} is not ${want[it]}" }
    }

    @Test fun everyBodyMadeAnObject() {
        val cases = Reference.cases("installed")
        for (case in cases) {
            val system = StarSystem(case.getValue("list").bytes, ByteArray(34), case.int("count"), null)
            val got = orbits.objects(system, moment(case, "date"), case.list("free").map { it.int }, moment(case, "now"))
            val want = case.list("objects").map { it as JsonArray }
            assertEquals(want.map { it[0].int to it[1].int }, got.map { it.slot to it.flag })
            for ((row, made) in want.zip(got)) assertNull(difference(row[2].bytes, made.bytes), "${made.name.decodeToString()} on ${case["date"]}")
        }
        assertEquals(20, cases.size)
    }

    @Test fun everyBodyMoved() {
        val names = HashSet<String>()
        for (case in Reference.cases("moved")) {
            val body = SpaceObject(case.getValue("before").bytes, 1, 0)
            orbits.move(body, moment(case, "to"))
            assertNull(difference(case.getValue("after").bytes, body.bytes), "${body.name.decodeToString()} to ${case["to"]}")
            names.add(body.name.decodeToString())
        }
        assertTrue(names.size >= 35, "$names")
    }

    @Test fun withoutRoomTheRestIsLeftOut() {
        val sol = Systems(World.galaxy, SystemBuilder(Original.program, World.numbers, World.names)).at(StarNumber(0xA925C600.toInt()))!!
        val date = Moment(1168800, Int.MIN_VALUE)
        val all = orbits.objects(sol, date)
        assertEquals(sol.bodies.size, all.size)
        val some = orbits.objects(sol, date, listOf(9, 7, 3))
        assertEquals(listOf(9, 7, 3), some.map { it.slot })
        assertEquals("Sol", some.first().name.decodeToString())
        assertEquals(0, orbits.objects(sol, date, emptyList()).size)
        val earth = all.single { it.name.decodeToString() == "Earth" }
        orbits.move(earth, date)
        assertEquals(listOf(earth.x, earth.y, earth.z), all.single { it.slot == earth.slot }.let { listOf(it.x, it.y, it.z) })
    }
}
