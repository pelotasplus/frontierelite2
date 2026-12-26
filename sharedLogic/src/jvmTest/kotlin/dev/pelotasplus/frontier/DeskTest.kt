package dev.pelotasplus.frontier

import dev.pelotasplus.frontier.draw.view.World
import dev.pelotasplus.frontier.rules.*
import dev.pelotasplus.frontier.rules.desk.Desk
import dev.pelotasplus.frontier.rules.trade.Boards
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Whole visits to a port, choice by choice, as the game's own code had them. */
class DeskTest {
    private val performer = Performer()

    private fun check(name: String, count: Int, noted: Int = 0) {
        val set = Reference.calls(name, "step4")
        assertEquals(count, set.cases.size)
        val wrong = performer.wrong(set)
        assertTrue(wrong.isEmpty(), "${wrong.size} of $count\n" + wrong.take(8).joinToString("\n"))
        assertEquals(0, performer.heldBack.size, "${performer.wanted}")
        assertEquals(noted, performer.noted, "offences")
    }

    @Test fun everyWalkAtTheDesk() = check("desk", 2928, noted = 33)

    @Test fun everyWalkInTheShop() = check("shop", 1430, noted = 5)

    @Test fun everyWalkAtTheCounters() = check("counters", 747)

    // ------------------------------------------------------------ the policeman

    private val state = performer.state
    private val desk = performer.rules.desk

    /** In a port, with the question due. */
    private fun asked(trust: Int = 0x5555370) {
        Reference.calls("desk", "step4").let { set -> state.load(set.before(set.cases.first { it.args[0] == false })) }
        state.law.trust = trust
        state.law.letter = 'M'.code
        state.law.question = Question(1, 2, 3)
        state.world.stageLeft = 0
        desk.open()
    }

    @Test fun theRightLetter() {
        for (key in listOf('M', 'm')) {
            asked()
            assertEquals(12, desk.letter)
            assertTrue(state.loop.hasNoKeys)
            desk.key(key.code)
            assertEquals(0x5555370 * 4, state.law.trust)
            assertEquals(null, desk.letter)
            assertEquals(false, state.loop.hasNoKeys)
            assertEquals(0xF4, state.loop.waitingKey)
        }
        asked(0x15000000)
        desk.key('M'.code)
        assertEquals(0x15554DC0, state.law.trust)
    }

    @Test fun twoWrongLettersCostAllTrust() {
        asked()
        desk.key('N'.code)
        assertEquals(0x555537, state.law.trust)
        asked(state.law.trust)
        desk.key('a'.code)
        assertTrue(state.law.trust <= 0x55553)
    }

    /** el2m12:1008: only A to Z are for the policeman. */
    @Test fun aFigureIsNoLetter() {
        asked()
        val before = state.snapshot()
        for (key in listOf('0', ' ', '[', '@', '{', '`')) assertEquals(false, desk.key(key.code), "$key")
        assertEquals(12, desk.letter)
        assertEquals(emptyList(), Performer.differences(state.snapshot(), before, listOf(0x4B69..0x4B6A)))
    }

    /** A letter waits from every landing on, also when nobody asks for it. The rows are chosen all the same. */
    @Test fun rowsAreChosenWhileALetterWaits() {
        asked()
        state.world.stageLeft = -1
        desk.open()
        assertEquals(null, desk.letter)
        desk.key('4'.code)
        assertEquals(Desk.MARKET, state.desk.page)
        desk.key(0x80)
        assertEquals(Desk.MARKET, state.desk.page)
        assertEquals('M'.code, state.law.letter)
    }

    // ------------------------------------------------------------ bribes and the board

    /** It is the station's place among the things that decides. The places are those of tools/desk.py. */
    @Test fun whoTakesABribe() {
        val taken = mapOf(
            0x984E to setOf(26, 33, 40, 47, 54, 61, 68),
            0x984F to setOf(6, 13, 20, 26, 27, 33, 34, 40, 41, 47, 54, 61, 68, 75, 82, 89, 96, 103, 110),
        )
        asked()
        for ((text, places) in taken) assertEquals(places, (1..114).filter { slot ->
            state.law.fine = 100
            state.career.money = 100_000
            desk.rows.clear()
            desk.rows.add(text, who = World.pointerTo(slot) + 0xF6)
            desk.choose(0)
            (state.law.fine == 0).also { isTaken -> if (!isTaken) assertEquals(20_100, state.law.fine) }
        }.toSet(), text.toString(16))
    }

    /** An advertisement that was answered leaves a gap: it is no row, and is not counted. */
    @Test fun aGapOnTheBoard() {
        asked()
        state.world.stageLeft = -1
        desk.open()
        desk.key('4'.code)
        val port = Port(state.world.data, state.desk.port)
        port.adverts = 3
        for (n in 0..2) port.put16(Boards.LIST + Boards.SIZE * n, if (n == 1) 0 else 0x982B)
        desk.open()
        desk.key('3'.code)
        assertEquals(Desk.ADVERTS, state.desk.page)
        assertEquals(listOf(0, 2), desk.rows.all.map { it.line })
        assertEquals(2, state.desk.many)
    }
}
