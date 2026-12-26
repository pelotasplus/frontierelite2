package dev.pelotasplus.frontier

import dev.pelotasplus.frontier.game.Lasting
import dev.pelotasplus.frontier.rules.*
import dev.pelotasplus.frontier.rules.files.Filing
import dev.pelotasplus.frontier.rules.files.SaveFolder
import dev.pelotasplus.frontier.rules.travel.TimeControl
import dev.pelotasplus.frontier.screens.Key
import dev.pelotasplus.frontier.screens.Next
import kotlin.test.*

/** Saving and loading as the player does it. */
class GamesTest {
    private fun Player.files(key: Int) = also {
        press(Key.ESCAPE)
        if (state.files.mode == 0) press(Key.ESCAPE)
        assertEquals(Filing.PREFERENCES, state.files.mode)
        press(key)
    }

    private fun Player.snapshot() = state.snapshot().also { data ->
        // Where the pointer was clicked, the time since, and the ending of the next name.
        fun gone(range: IntRange) { for (at in range) data[AT_1F78 + at - 0x1F78] = 0 }
        gone(0x2005..0x2008)
        gone(0x204F..0x2052)
    }.copyOf(AT_4600)

    @Test fun saveAndGoOn() {
        val player = Player(0x201).alone().launch()
        player.go(20).press(Player.ENGINE).until("the flight") { player.doing == Doing.BY_HAND }
        // The flames of others are drawn by chance.
        for (ship in player.state.things) if (ship.flag != 0 && ship.mover == ANOTHERS && ship.order < Order.MISSILE) player.state.remove(ship)
        // Their places are free for more dust.
        player.go(20)
        player.files(SAVE).press(ENTER)
        assertEquals(1, player.lasting.disk.find(FOLDER, false).size)
        assertNull(player.screen.game.rules.filing.notice)
        player.press(Key.F1)
        val view = player.view()
        val panel = player.panel()
        val saved = player.snapshot()
        player.go(100)
        assertFalse(view.contentEquals(player.view()))
        player.files(LOAD).press(FIRST_FILE)
        player.go()
        assertTrue(player.state.cockpit.isOpen)
        val loaded = player.snapshot()
        assertContentEquals(view, player.view(), "another view than after saving")
        assertContentEquals(panel, player.panel(), "another panel than after saving")
        // One pass more or less went by: the dice, and how often each thing was moved.
        val other = saved.indices.filter { saved[it] != loaded[it] } - DICE - (0..<114).map { THINGS + 286 * it + 0x13 }
        assertEquals(emptyList(), other.map { it.toString(16) })
        player.go(100)
        val once = player.snapshot()
        player.files(LOAD).press(FIRST_FILE).go(101)
        assertContentEquals(once, player.snapshot(), "the same file leads elsewhere")
    }

    @Test fun loadFromTheStart() {
        val first = Player(0x101)
        // Nothing was saved in this run: the list comes, and it is empty.
        for (how in listOf(LAST, LIST)) {
            val none = Player(how, first.lasting)
            assertEquals(Filing.LOAD, none.state.files.mode)
            assertTrue(none.screen.game.rules.filing.rows.none { it.size > 0 })
        }
        first.state.career.money = 123_456
        first.files(SAVE).press(ENTER)
        first.press(F10)
        assertSame(Next.Leave, first.last)
        val last = Player(LAST, first.lasting)
        assertEquals(0, last.state.files.mode)
        assertTrue(last.state.cockpit.isOpen)
        assertEquals(123_456, last.state.career.money)
        val listed = Player(LIST, first.lasting)
        assertEquals(Filing.LOAD, listed.state.files.mode)
        listed.press(FIRST_FILE)
        assertEquals(0, listed.state.files.mode)
        assertEquals(123_456, listed.state.career.money)
        listed.go(50)
        assertSame(Next.Stay, listed.last)
        // In another run nothing is known of the last file, but it is in the folder.
        val another = Player(LAST, Lasting(first.lasting.disk))
        assertEquals(Filing.LOAD, another.state.files.mode)
        assertEquals(1, another.screen.game.rules.filing.rows.count { it.size > 0 })
    }

    /** The list was open when a file came from outside. */
    @Test fun aFileComesWhileTheListIsOpen() {
        val folder = SaveFolder()
        val player = Player(LIST, Lasting(folder))
        fun files() = player.screen.game.rules.filing.rows.filter { it.size > 0 }.map { it.name }
        assertEquals(emptyList(), files())
        folder.put("KATE._07", ByteArray(700))
        player.screen.filesChanged()
        assertEquals(listOf("KATE._07"), files())
        // Elsewhere nothing opens by it.
        val other = Player(1, Lasting(folder))
        other.screen.filesChanged()
        assertEquals(0, other.state.files.mode)
    }

    /** What stands on the key of the minus with Shift is a sign of a name, the minus is none. */
    @Test fun theLineInAName() {
        val player = Player(1)
        player.files(SAVE).press(Filing.NAME_KEY, 'B'.code, 'b'.code, '_'.code, '-'.code)
        assertEquals("JamesonB", player.state.career.name.decodeToString())
        repeat(8) { player.press(8) }
        player.press('B'.code, 'b'.code, '_'.code)
        assertEquals("Bb_", player.state.career.name.decodeToString())
    }

    /** What waits to be said is in the save with its values and who says it. The one that is on the screen is not drawn again, as in the original. */
    @Test fun whatWasSaid() {
        val player = Player()
        player.until("silence") { player.shown == null }
        // The fee of a landing twice: another sum each.
        val rules = player.screen.game.rules
        player.state.said.clear()
        rules.events.send(5, player.state.ship)
        player.state.sayFrom(player.state.things.first { it.flag != 0 && it.mover == ANOTHERS }, 0x98A4)
        player.go()
        val first = assertNotNull(rules.messages.message)
        player.files(SAVE).press(ENTER, Key.F1)
        fun Player.second() = until("the second") { screen.game.rules.messages.message.let { it != null && it.text != first.text } }.go()
        player.second()
        val second = assertNotNull(rules.messages.message)
        player.press(Key.ESCAPE, Key.ESCAPE, F10)
        val next = Player(LAST, player.lasting)
        assertNull(next.screen.game.rules.messages.message)
        next.second()
        val again = assertNotNull(next.screen.game.rules.messages.message)
        assertEquals(second.text, again.text)
        assertEquals(second.values.c, again.values.c)
        assertContentEquals(second.sender, again.sender)
        fun Player.middle() = panel().asList().chunked(320).drop(1).take(18).map { it.subList(0x59, 0xE6) }
        assertEquals(player.middle(), next.middle())
    }

    /** The games of the original, with what this app has no rules for yet: it stays as it is. */
    @Test fun aCareersSave() {
        val saves = Reference.head("saves", "step4").list("cases").map { Case(it.obj) }.filter { it.name.startsWith("0OWN") || it.name.startsWith("AGAIN") }
        assertEquals(10, saves.size)
        for (save in saves) {
            val lasting = Lasting(SaveFolder(mapOf(save.name to save.bytes("file"))))
            val player = Player(LIST, lasting).press(FIRST_FILE)
            val state = player.state
            assertEquals(0, state.files.mode, save.name)
            fun kept() = KEPT.map { state.world.data.copyOfRange(it.first, it.last + 1).toList() }
            val before = kept()
            fun hunters() = state.things.filter { it.flag != 0 && it.mover == ANOTHERS && it.owner == HUNTER && it.goal == state.world.ship }
            assertEquals(emptyList(), hunters(), save.name)
            if (state.world.state != Doing.JUMPING) {
                player.press(TimeControl.FIRST + 1)
                assertEquals(1, TimeControl.number(state.time.pace), save.name)
                player.press(TimeControl.FIRST)
            }
            player.go(500)
            assertSame(Next.Stay, player.last, save.name)
            assertEquals(emptyList(), hunters(), save.name)
            for ((n, bytes) in kept().withIndex()) assertEquals(before[n], bytes, "${save.name}: DS:${KEPT[n].first.toString(16)}")
            // And it can be saved again.
            state.career.name = "SECOND".encodeToByteArray()
            state.career.shout()
            player.files(SAVE).press(ENTER, F10)
            assertEquals(2, lasting.disk.find(FOLDER, false).size, save.name)
            val again = Player(LAST, lasting)
            assertTrue(again.state.cockpit.isOpen, save.name)
            assertEquals(before, KEPT.map { again.state.world.data.copyOfRange(it.first, it.last + 1).toList() }, save.name)
        }
    }

    private companion object {
        const val FOLDER = "C:\\COMMANDR\\"
        const val LAST = 0x501
        const val LIST = 0x401
        const val LOAD = 0xF7
        const val SAVE = 0xF8
        const val F10 = 0xFA
        const val ENTER = 0x0D
        /** After the drive and the way back. */
        const val FIRST_FILE = 0x82
        const val HUNTER = 0xFB
        const val THINGS = 0x74 + 0x60
        const val AT_1F78 = 0x74 + 0x60 + 114 * 286 + 0x400
        const val AT_4600 = AT_1F78 + 0x1008
        /** DS:1fcf and 1fd9. */
        val DICE = (listOf(0x1FCF) + (0x1FD9..0x1FE0)).map { AT_1F78 + it - 0x1F78 }
        /** Rank and reputation, passengers, contracts, crew, machines. */
        val KEPT = listOf(0x20ED..0x20F4, 0x2119..0x211A, 0x4BFF..0x4C00, 0x4C1D..0x4FE0, 0x4FE1..0x50E2, 0x50E3..0x515E, 0x518F..0x5192, 0x5193..0x5200)
    }
}
