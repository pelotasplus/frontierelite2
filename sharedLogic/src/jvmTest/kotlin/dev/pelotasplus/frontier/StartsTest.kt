package dev.pelotasplus.frontier

import dev.pelotasplus.frontier.draw.paint.Canvas
import dev.pelotasplus.frontier.draw.view.World
import dev.pelotasplus.frontier.game.Game
import dev.pelotasplus.frontier.numbers.Dice
import dev.pelotasplus.frontier.rules.*
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotSame
import kotlin.test.assertTrue

/** The pictures of the three starts, against tools/starts.py, whose ship is that of the running game in each. */
class StartsTest {
    private fun world(start: Int) = Game(Original.program, Recorded.scenery, start, isPeaceful = true).state.world

    private fun World.look(case: Case) {
        look = case.int("way")
        case.ints("look").let { (across, up) -> outsideAcross = across; outsideUp = up }
    }

    private companion object {
        /** Who stands in each berth of a port. */
        const val WHO = 0xA6
        const val LAST_BERTH = 0xA4
    }

    @Test fun everyStart() {
        val cases = Reference.stream("starts").toList()
        val wrong = cases.mapNotNull { case ->
            val world = world(case.int("start")).also { it.look(case) }
            // The first pass sets these.
            world.self.order = Order.DOCKED
            world.listTop = case.int("top")
            Dice().let { world.dice.a = it.a; world.dice.b = it.b }
            val theirs = case.list("things").associate { it.list[0].int to it.list }
            // Of the ships of others the model of the start knows nothing: NewGameTest has those.
            for (thing in world.things) if (thing.slot !in theirs) thing.flag = 0
            for (port in world.things.filter { it.flag != 0 && it.traits and Trait.STATION != 0 }) for (berth in 0..port.u16(LAST_BERTH)) if (port.u8(WHO + berth) !in theirs) port.put8(WHO + berth, 0)
            for (n in world.things.indices) {
                val (_, flag, record) = theirs[n] ?: continue
                assertEquals(flag.int, world.things[n].flag, "flag of $n")
                assertEquals(emptyList(), record.bytes.indices.filter { record.bytes[it] != world.things[n].bytes[it] }.map { "${it.toString(16)} ${record.bytes[it]} ${world.things[n].bytes[it]}" }, "${case.name}, thing $n")
            }
            assertEquals(theirs.keys, world.things.filter { it.flag != 0 }.map { it.slot }.toSet())
            assertEquals(listOf("state", "ship", "clock", "day", "pad", "distance", "station").map(case::int),
                listOf(world.state, world.ship, world.clock, world.day, world.pad, world.outsideDistance and 0xFFFF, world.station!!.slot))
            val canvas = Canvas(Passes.art)
            Recorded.views.paint(world, Recorded.views.build(world), canvas)
            Passes.wrong(case, Passes.Drawn(canvas.pixels, world.colours, world.dice))?.let { "${case.name}: $it" }
        }
        assertEquals(12, cases.size)
        assertTrue(wrong.isEmpty(), wrong.joinToString("\n"))
    }

    @Test fun everyStartIsNew() {
        for (n in 1..3) {
            val one = world(n)
            val before = one.self.bytes.copyOf()
            one.self.bytes.fill(1)
            val other = world(n)
            assertNotSame(one, other)
            assertContentEquals(before, other.self.bytes)
        }
    }

    @Test fun thereIsNoOther() {
        for (n in listOf(0, 4, 5, -1)) assertFailsWith<IllegalStateException> { world(n) }
    }
}
