package dev.pelotasplus.frontier

import dev.pelotasplus.frontier.data.Fields
import dev.pelotasplus.frontier.data.SaveFile
import dev.pelotasplus.frontier.draw.view.Scenery
import dev.pelotasplus.frontier.game.Game
import dev.pelotasplus.frontier.game.GameBoard
import dev.pelotasplus.frontier.game.NewGame
import dev.pelotasplus.frontier.game.Pages
import dev.pelotasplus.frontier.game.Rules
import dev.pelotasplus.frontier.galaxy.Square
import dev.pelotasplus.frontier.galaxy.StarNumber
import dev.pelotasplus.frontier.rules.*
import dev.pelotasplus.frontier.rules.desk.Desk
import dev.pelotasplus.frontier.rules.desk.StatusBook
import dev.pelotasplus.frontier.rules.files.Health
import dev.pelotasplus.frontier.screens.Input
import dev.pelotasplus.frontier.screens.Key
import java.util.Collections
import java.util.concurrent.ExecutionException
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.TimeoutException
import kotlin.concurrent.thread
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Saved games of the original, and of our own. */
class SavesTest {
    private val set = Reference.head("saves", "step4")
    private val cases = set.list("cases").map { Case(it.obj) }
    private val good = cases.filter { it.json.getValue("good").toString() == "true" }
    private val health = Health(Original.program)

    private fun state() = State.of(Original.program)
    private fun read(name: String) = assertNotNull(SaveFile.read(good.first { it.name == name }.bytes("file")), name)

    @Test fun everySaveComesBack() {
        assertEquals(12, good.size)
        for (case in good) {
            val file = case.bytes("file")
            val save = assertNotNull(SaveFile.read(file), case.name)
            assertEquals(null, health.trouble(save), case.name)
            val again = state().apply { take(save) }.toSave()
            // What the original adds to make the length even is whatever was in the memory.
            assertTrue((0..0xFF).any { again.write(it.toByte()).contentEquals(file) }, case.name)
        }
    }

    @Test fun memoryAfterLoading() {
        val skip = ranges(set.list("skip")).flatten().map { it - GLOBALS }.toSet()
        val held = good.filter { it.has("held") }
        assertEquals(5, held.size)
        for (case in held) {
            val found = state().apply { take(read(case.name)) }.toSave()
            val expected = case.json.getValue("held").obj
            for ((name, part) in PARTS zip found.parts) {
                val bytes = unpack(expected.getValue(name).text)
                val wrong = bytes.indices.filter { part[it] != bytes[it] && !(name == "globals_" && it in skip) }
                assertEquals(emptyList(), wrong, "${case.name}, $name")
            }
        }
    }

    /** A number that is no tune would lead the driver anywhere; one below 0 is none at all. */
    @Test fun aTuneInASave() {
        val heard = Heard()
        for (tune in listOf(-0x8000, -2, -1, 0, 8, 9, 0x7FFF)) {
            val save = state().apply { take(read("0OWN4._01")); files.tune = tune }.toSave()
            assertEquals(tune <= 8, health.isGood(save), "$tune")
            if (tune > 8) continue
            val rules = Rules(state().apply { take(assertNotNull(SaveFile.read(save.write()))) }, Recorded.scenery, sounds = heard)
            rules.goOn()
            assertEquals(if (tune >= 0) listOf(tune) else emptyList(), heard.take().filter { it.slot == Heard.TUNE }.map { it.given[0] })
        }
    }

    /** One without a card writes no tune but 0, which is a tune where there is a card; one with music plays on without. */
    @Test fun aGameSavedWithMusic() {
        val board = GameBoard(state().apply { take(read("0OWN4._01")) })
        assertEquals(0, board.tune)
        for (tune in listOf(4, -1)) {
            val save = state().apply { take(read("0OWN4._01")); files.tune = tune }.toSave()
            assertEquals(setOf(0, 1, 2, 3, 4), play(assertNotNull(SaveFile.read(save.write())), Recorded.scenery))
        }
    }

    @Test fun theBadOnes() {
        val bad = cases - good.toSet()
        assertEquals(setOf("lone-zero._01", "BAD._01", "SMALL._01"), bad.map { it.name }.toSet())
        for (case in bad) assertNull(SaveFile.read(case.bytes("file")), case.name)
        assertNull(SaveFile.read(ByteArray(0)))
    }

    /** The states in which the recorded flights, jumps, careers and walks begin. */
    private fun starts(): List<Pair<String, ByteArray>> {
        val names = (1..15).map { "fly$it" to "step3" } + (1..6).map { "jump$it" to "step3" } +
            Original.folder("frontier.reference.dir").resolve("step4").list()!!.filter { it.startsWith("career") }.sorted().map { it.removeSuffix(".json.gz") to "step4" }
        return names.flatMap { (name, step) -> Reference.courses(name, step).map { "$name: ${it.name}" to it.start } } +
            listOf("desk", "desk-radio", "counters", "counters-radio").flatMap { name -> Reference.calls(name, "step4").bases.mapIndexed { n, base -> "$name $n" to base } }
    }

    @Test fun everyRecordedStateIsGood() {
        val starts = starts()
        assertTrue(starts.size > 80, "${starts.size}")
        for ((name, start) in starts) {
            val before = state().apply { load(start) }.toSave()
            assertEquals(null, health.trouble(before), name)
            val after = state().apply { take(assertNotNull(SaveFile.read(before.write()), name)) }
            for ((a, b) in before.parts zip after.toSave().parts) assertContentEquals(a, b, name)
            // All that a save has is as it was.
            val memory = after.snapshot()
            assertContentEquals(start.copyOf(OBJECTS), memory.copyOf(OBJECTS), name)
            assertContentEquals(start.copyOfRange(FIRST_GLOBAL, LAST_GLOBAL), memory.copyOfRange(FIRST_GLOBAL, LAST_GLOBAL), name)
        }
    }

    /** Each new game leaves in the save what the original does: the name of the system, the line about its star, and what the modules hear. */
    @Test fun ourOwnLine() {
        for ((name, choice) in listOf("jameson._01" to 1, "0OWN1._01" to 3)) {
            val rules = Rules(state(), Recorded.scenery)
            NewGame(rules).apply { first() }.start(choice)
            val save = rules.state.toSave()
            assertContentEquals(read(name).stack, save.stack, name)
            assertContentEquals(read(name).events, save.events, name)
        }
    }

    @Test fun theLineOfAnotherStar() {
        val rules = Rules(state(), Recorded.scenery)
        NewGame(rules).apply { first() }.start(1)
        val galaxy = rules.scenery.galaxy
        val names = mutableSetOf<String>()
        for (star in galaxyStars(rules)) {
            rules.jumps.choose(star)
            val stack = rules.state.toSave().stack
            assertContentEquals(star.name, stack.takeWhile { it != 0.toByte() }.toByteArray())
            assertContentEquals(galaxy.kindText(star), stack.drop(0x11).takeWhile { it != 0.toByte() }.toByteArray())
            names += stack.drop(0x11).takeWhile { it != 0.toByte() }.toByteArray().decodeToString()
        }
        assertTrue(names.size > 5, "$names")
    }

    private fun galaxyStars(rules: Rules) = with(dev.pelotasplus.frontier.galaxy.StarNumber(rules.state.here.star).square) {
        (-2..2).flatMap { dx -> (-2..2).map { dy -> dev.pelotasplus.frontier.galaxy.Square(x + dx, y + dy) } }
            .flatMap { square -> List(rules.scenery.galaxy.count(square)) { rules.scenery.galaxy.facts(dev.pelotasplus.frontier.galaxy.StarNumber(square, it)) } }.filterNotNull()
    }

    /** Files that somebody changed: each is refused, or can be played. */
    @Test fun aChangedByte() {
        // Each file for itself, and with a painter of its own.
        val found = Collections.synchronizedList(mutableListOf<Throwable>())
        CHANGED.mapIndexed { n, name -> thread { runCatching { sweep(1000, 1993 + n, Scenery(Original.program), listOf(name)) }.onFailure(found::add) } }.forEach { it.join() }
        assertEquals(emptyList(), found.map { it.message })
    }

    fun sweep(each: Int, seed: Int, scenery: Scenery = Recorded.scenery, names: List<String> = CHANGED) {
        val dice = Random(seed)
        val wrong = mutableListOf<String>()
        var played = 0
        // One after the other, for they share what draws; in a thread of its own, for one may never end.
        var thread: Thread? = null
        fun worker() = Executors.newSingleThreadExecutor { run -> Thread(run).also { it.isDaemon = true; thread = it } }
        var worker = worker()
        for ((what, save) in changes(dice, each, names)) {
            val file = runCatching { save?.write() }.getOrNull() ?: continue
            val again = assertNotNull(SaveFile.read(file), what)
            if (!health.isGood(again)) continue
            try {
                worker.submit { play(again, scenery) }.get(10, TimeUnit.SECONDS)
                played++
            } catch (e: TimeoutException) {
                wrong += "$what: never ends at ${thread?.stackTrace?.take(12)?.joinToString(" < ") { "${it.fileName}:${it.lineNumber}" }} ${told(again, what)}"
                worker.shutdownNow()
                worker = worker()
            } catch (e: ExecutionException) {
                wrong += "$what: ${e.cause} ${e.cause?.stackTrace?.take(6)?.joinToString(" < ") { "${it.fileName}:${it.lineNumber}" }} ${told(again, what)}"
            }
        }
        worker.shutdownNow()
        assertTrue(wrong.isEmpty(), "${wrong.size} of $played:\n" + wrong.joinToString("\n"))
        assertTrue(3 * played > 2 * each * names.size, "only $played can be played")
    }

    /** The lists of contracts, passengers, hands and machines with any byte of them changed: refused, or their pages can be seen. */
    @Test fun whatIsCarried() {
        val dice = Random(4)
        val wrong = mutableListOf<String>()
        var seen = 0
        repeat(2000) { n ->
            val state = state().apply { take(read("0OWN4._01")) }
            val data = state.world.data
            carries(state)
            // The first as they should be, to know that they can be seen.
            val (from, size) = LISTS.random(dice)
            val at = from + dice.nextInt(size)
            if (n > 0) data[at] = if (dice.nextBoolean()) dice.nextInt(256).toByte() else dice.nextInt(20).toByte()
            val save = state.toSave()
            if (n == 0) assertNull(health.trouble(save))
            if (!health.isGood(save)) return@repeat
            seen++
            val game = Game(Original.program, Recorded.scenery, 1) { Pages(it) }
            game.state.take(save)
            game.rules.goOn()
            for (page in listOf(StatusBook.THE_CREW, StatusBook.CLIENTS, StatusBook.CONTRACTS, StatusBook.MACHINES)) runCatching {
                game.pass(Input(keys = listOf(Key.F1)), 2)
                game.state.status.next = page
                game.pass(Input(keys = listOf(Key.F3)), 2)
                assertEquals(page, game.state.status.page)
            }.onFailure { wrong += "DS:${at.toString(16)} = ${data[at].toInt() and 0xFF}, page $page: $it" }
        }
        assertTrue(wrong.isEmpty(), "${wrong.size} of $seen:\n" + wrong.take(40).joinToString("\n"))
        assertTrue(seen > 1200, "only $seen can be seen")
    }

    /** A number that is no text, wherever one is kept, and more than the lists of a port can hold: refused, or left out where it would be seen. */
    @Test fun whatIsNoText() {
        fun port(state: State) = checkNotNull(state.world.station).let { here -> state.ports.all.firstOrNull { it.slot == here.number } ?: state.ports.at(state.ports.count + 1) }
        val ways = mapOf<String, State.() -> Unit>(
            "a killing by nobody" to { carries(this); world.data[0x4FE3] = 0x81.toByte() },
            "a killing that needs more" to { carries(this); world.data[0x4FE3] = 0xA1.toByte() },
            "a message that waits" to { panel.hasMessage = true; words(0x4B75, 0x1C, 0xFFFF); words(0x4B0B, 0, 0) },
            "the message that is seen" to { panel.hasMessage = true; panel.isScannerOn = false; cockpit.areWeaponsShown = false; words(0x4B0F, 0xFFFF) },
            "a place of the message that is no letter" to { panel.hasMessage = true; words(0x4B75, 0x1C, 0x1C) },
            "less than no advertisement" to { port(this).run { adverts = 0xFFFF; put16(0x7E, 0xFFFF) } },
            "a star of no kind" to { panel.jumpChosen = 1; words(0x218D, 0xFFFF) },
            "an ending" to { words(0x55B9, 0xFFFF, 0xFFFF) },
            "a port out of the list" to { ports.count = 0; ports.at(0).slot = 1; ports.at(1).run { adverts = 0x7FFF; shipsForSale = 0x7FFF; put16(0x7E, 0xFFFF) } },
            "a port out of the full list" to { for (n in 0..<ports.count) ports.at(n).slot = 1; ports.count = 18; for (n in 0..<18) ports.at(n).run { slot = 1; adverts = 0; shipsForSale = 0 } },
        )
        val wrong = good.map { it.name }.flatMap { name ->
            ways.mapNotNull { (what, change) ->
                val before = state().apply { take(read(name)) }
                if (what.startsWith("less") && before.world.station == null) return@mapNotNull null
                val save = before.apply(change).toSave()
                if (!health.isGood(save)) null else runCatching { play(save, Recorded.scenery) }.exceptionOrNull()?.let { "$name, $what: $it at ${it.stackTrace.take(5).joinToString { at -> "${at.fileName}:${at.lineNumber}" }}" }
            }
        }
        assertTrue(wrong.isEmpty(), wrong.joinToString("\n"))
    }

    @Test fun allPagesAreSeen() = assertEquals(setOf(0, 1, 2, 3, 4), play(read("0OWN4._01"), Recorded.scenery))

    private fun State.words(at: Int, vararg values: Int) = Fields(world.data).words(at, values.size).set(values)

    private fun changes(dice: Random, each: Int, names: List<String>): Sequence<Pair<String, SaveFile?>> = names.asSequence().flatMap { name ->
        val file = good.first { it.name == name }.bytes("file")
        // The checksum is a weak one: some pass.
        generateSequence { }.take(each).map {
            val at = dice.nextInt(file.size)
            "$name, byte $at of the file" to SaveFile.read(file.copyOf().also { it[at] = (it[at].toInt() xor dice.nextInt(1, 256)).toByte() })
        } + generateSequence { }.take(each).map {
            val save = read(name)
            // Half of them where something is.
            val all = save.parts.flatMap { it.asList() }
            val at = if (dice.nextBoolean()) dice.nextInt(all.size) else all.indices.filter { all[it] != 0.toByte() }.random(dice)
            val value = dice.nextInt(1, 256)
            "$name with ${change(save, at, value)}" to save
        }
    }

    /** Which pages of the files were open. */
    private fun play(save: SaveFile, scenery: Scenery): Set<Int> {
        val game = Game(Original.program, scenery, 1) { Pages(it) }
        game.state.take(save)
        game.rules.goOn()
        // The page that has saved it is open in it; the one that loads closes.
        game.state.files.mode = 0
        // And it stands still.
        game.pass(Input(keys = listOf(0xC1)), 2)
        repeat(25) { game.pass(Input(held = setOf(Cockpit.SPACE)), 2) }
        // Each page once: the desk or the radio, about ourselves, the maps, the preferences, and what they lead to.
        val modes = HashSet<Int>()
        for (key in WAYS) {
            if (game.state.files.mode == 0 || key != Key.ESCAPE) game.pass(Input(keys = listOf(key)), 2)
            modes += game.state.files.mode
        }
        // The board, and what its rows and the first answers do.
        for (row in 0x80..0x86) for (key in listOf(0xF4, '1'.code + maxOf(game.rules.desk.rows.all.indexOfFirst { it.text == Desk.BOARD }, 0), row, 0x80, 0x81, 0x82)) {
            game.pass(Input(keys = listOf(key)), 2)
        }
        // And a fight, with whatever it has.
        game.pass(Input(keys = listOf(Key.F1)), 2)
        for (pylon in 0..8) for (key in FIGHT) {
            if (key == 'm'.code) game.state.cockpit.armed = pylon
            game.pass(Input(keys = listOf(key), held = setOf(Cockpit.SPACE)), 2)
        }
        repeat(25) { game.pass(Input(held = setOf(Cockpit.SPACE)), 2) }
        return modes
    }

    /** What is different in it, when a byte of the file was changed. */
    private fun told(save: SaveFile, what: String): String {
        val old = read(what.substringBefore(",").substringBefore(" with"))
        return (PARTS zip (old.parts zip save.parts)).flatMap { (name, both) ->
            both.first.indices.filter { both.first[it] != both.second[it] }.map { place(name, it) + "=" + (both.second[it].toInt() and 0xFF).toString(16) }
        }.take(20).toString()
    }

    private fun place(part: String, at: Int): String {
        val inThings = at - 0x74 - 0x60
        return when {
            part == "globals_" -> "DS:${(at + GLOBALS).toString(16)}"
            part == "objects" && inThings >= 0 -> "thing ${inThings / 286 + 1} + ${(inThings % 286).toString(16)}h"
            else -> "$part + ${at.toString(16)}h"
        }
    }

    /** What was changed, by its address. */
    private fun change(save: SaveFile, at: Int, value: Int): String {
        var left = at
        for ((name, part) in PARTS zip save.parts) {
            if (left < part.size) {
                val old = part[left].toInt() and 0xFF
                part[left] = (old xor value).toByte()
                return "${place(name, left)} from ${old.toString(16)} to ${(old xor value).toString(16)}"
            }
            left -= part.size
        }
        error("No byte $at")
    }

    private companion object {
        /** Two contracts, a passenger, a hand and a machine: where they begin and how long they are. */
        val LISTS = listOf(0x4FE3 to 0x54, 0x4C1D to 0x10, 0x50E3 to 6, 0x5193 to 0x34)
        val PARTS = listOf("objects", "states", "events", "globals_", "stack")
        val CHANGED = listOf("jameson._01", "0OWN2._01", "0OWN4._01")
        const val GLOBALS = 0x1FC1
        val FIGHT = "mebd".map { it.code }
        val WAYS = listOf(
            0xF4, 0x31, 0x32, 0x33, 0xF4, 0x32, 0x31, 3, 0x32, 3, 0x33, 0x90, 3, 0xF4, 0x33, 0x31, 0xF4, 0x34, 0x80, 0x90, 6, 5, 0xF3, 0xF3, 0xF3, 0xF3, 0xF3, 0xF3, 0xF3, 0xF3,
            0xF2, 0xF6, 0xF2, 0xFA, 0xF7, 0xF8, 0xF2, 0xF2, 0xF1, 0xF1, 0xF1, 7, 7, 0xF7, 0xF8, 0xF9, 0xF1, 0xF5, 0xF5, 0xC2,
        )
        /** In a snapshot: the flags and things, and DS:1fc1 to DS:2f7f. */
        const val OBJECTS = 0x74 + 0x60 + 114 * 286
        const val FIRST_GLOBAL = OBJECTS + 0x400 + (0x1FC1 - 0x1F78)
        const val LAST_GLOBAL = FIRST_GLOBAL + 0x1008 - (0x1FC1 - 0x1F78)
    }
}
