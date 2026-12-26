package dev.pelotasplus.frontier

import dev.pelotasplus.frontier.audio.Driver
import dev.pelotasplus.frontier.audio.Writes
import dev.pelotasplus.frontier.audio.nextTune
import java.security.MessageDigest
import kotlin.test.Test
import kotlin.test.assertEquals

/** The two drivers against the original's own code, run alone, and against what the live game sent to its ports. */
class DriversTest {
    private val writes = Writes()
    private val states = mapOf("speaker" to listOf(0x92..0x92, 0x19E..0x1B6), "adlib" to listOf(0x92..0x94, 0xBD..0xC6, 0x562..0x849))

    private fun state(device: String, driver: Driver) = MessageDigest.getInstance("SHA-1").digest(
        states.getValue(device).map { driver.memory.bytes.copyOfRange(it.first, it.last + 1) }.reduce(ByteArray::plus)).toHexString().take(12)

    /** What a step of a script writes, by tick. */
    private fun step(driver: Driver, board: Board, step: List<kotlinx.serialization.json.JsonElement>): List<Pair<Int, String>> {
        fun number(i: Int) = step[i].bits
        val said = ArrayList<Pair<Int, String>>()
        when (step[0].text) {
            "put" -> board.switches[number(1)] = number(2)
            "set" -> unpack(step[2].text).copyInto(driver.memory.bytes, number(1))
            "order" -> (driver as dev.pelotasplus.frontier.audio.Adlib).order(number(1))
            "tick" -> repeat(number(1)) { tick ->
                writes.clear()
                driver.tick(writes)
                if (writes.size > 0) said += tick to writes.hex()
            }
            "call" -> {
                writes.clear()
                driver.call(number(1), number(2), number(3), number(4), writes)
                if (writes.size > 0) said += 0 to writes.hex()
            }
        }
        return said
    }

    private fun follow(case: Case, device: String, driver: Driver, board: Board) {
        for ((n, pair) in case.list("script").zip(case.list("said")).withIndex()) {
            val (script, theirs) = pair
            val ours = step(driver, board, script.list)
            val where = "$device ${case.name}, step $n: $script"
            assertEquals(theirs.list[0].list.map { it.list[0].bits to it.list[1].text }, ours, where)
            // The speaker leaves that word as it is.
            if (device == "adlib") assertEquals(theirs.list[1].bits, board.tune, where)
            assertEquals(theirs.list[2].text, state(device, driver), where)
        }
    }

    private fun Case.dice() = list("dice").map { it.numbers() }.iterator()

    private fun everyRun(device: String, many: Int) {
        val cases = Reference.stream(device, "step7").toList()
        assertEquals(many, cases.size)
        for (case in cases) {
            val dice = case.dice()
            val board = Board(dice = dice)
            follow(case, device, driver(device, board), board)
            assertEquals(false, dice.hasNext(), case.name)
        }
    }

    @Test fun everyRunOfTheSpeaker() = everyRun("speaker", 410)
    @Test fun everyRunOfTheAdlib() = everyRun("adlib", 504)

    @Test fun everyChoiceOfATune() {
        val cases = Reference.stream("asked", "step7").filter { it.text("kind") == "adlib" }.toList()
        assertEquals(800, cases.size)
        for (case in cases) {
            val (allowed, asked, now, music) = case.ints("in")
            val board = Board(dice = case.dice())
            board.switches[0x463B] = music
            for (n in 0..8) board.switches[0x4640 + n] = allowed shr n and 1
            board.tune = now
            driver("adlib", board).tune(asked)
            assertEquals(case.int("out"), board.tune, "${case.json}")
        }
    }

    /** ORIGINAL BUG kept: the dice never give the last tune, however often they are thrown. */
    @Test fun theDiceNeverGiveTheLast() {
        val board = object : dev.pelotasplus.frontier.audio.Switchboard by Board() {
            var thrown = 0
            override fun isAllowed(tune: Int) = tune == 7
            override fun below(n: Int) = (thrown++ % n)
        }
        assertEquals(7, nextTune(-1, board))
        assertEquals(40, board.thrown, "It is found only after all throws.")
    }

    private fun begun(case: Case, dice: Iterator<IntArray>?): Pair<Driver, Board> {
        val start = Case(case.json.getValue("start").obj)
        val board = Board(start.bytes("game"), dice)
        val driver = driver(case.text("device"), board)
        start.bytes("driver").let { it.copyInto(driver.memory.bytes, 0, 0, minOf(it.size, 0x10000)) }
        board.tune = start.int("tune")
        return driver to board
    }

    @Test fun everyClick() {
        val cases = Reference.stream("clicks", "step7").toList()
        assertEquals(12, cases.size)
        for (case in cases) begun(case, case.dice()).let { (driver, board) -> follow(case, case.text("device"), driver, board) }
    }

    @Test fun everyFlightWithSound() {
        val cases = Reference.stream("played", "step7").toList()
        assertEquals(8, cases.size)
        for (case in cases) {
            val (driver, board) = begun(case, null)
            for ((n, event) in case.list("events").withIndex()) {
                val (slot, ax, bx, cx, running) = event.list.take(5).map { it.bits }
                board.switches[0x5709] = running
                writes.clear()
                driver.call(slot, ax, bx, cx, writes)
                assertEquals(event.list[5].text, writes.hex(), "${case.name}, event $n")
            }
        }
    }
}
