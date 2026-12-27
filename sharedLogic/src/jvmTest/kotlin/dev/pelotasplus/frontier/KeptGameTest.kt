package dev.pelotasplus.frontier

import dev.pelotasplus.frontier.data.SaveFile
import dev.pelotasplus.frontier.draw.view.Look
import dev.pelotasplus.frontier.game.FlightScreen
import dev.pelotasplus.frontier.game.KeptGame
import dev.pelotasplus.frontier.game.Lasting
import dev.pelotasplus.frontier.rules.*
import dev.pelotasplus.frontier.rules.files.Filing
import dev.pelotasplus.frontier.rules.files.SaveFolder
import dev.pelotasplus.frontier.rules.own.Middle
import dev.pelotasplus.frontier.screens.Hands
import dev.pelotasplus.frontier.screens.Key
import kotlin.test.*

/** A game that the app keeps by itself, when nobody asked for a save. */
internal class KeptGameTest : Living() {
    /** As it comes back from the file. */
    private fun Player.kept(): KeptGame? = screen.keep()?.let { assertNotNull(KeptGame.read(it.write())) }

    /** In another run of the app. */
    private fun again(kept: KeptGame, lasting: Lasting = Lasting(SaveFolder())): Player {
        val heard = Heard()
        return Player(lasting = lasting, heard = heard, made = assertNotNull(FlightScreen.resume(Original.program, Recorded.scenery, kept, lasting, heard)))
    }

    /** The same game by the original's own way, without a pass between: saved with F8, and loaded in the next. */
    private fun Player.savedAndLoaded(): Player {
        val open = Triple(state.files.mode, state.cockpit.scene, state.cockpit.isLive)
        // As the page of the files leaves the view.
        state.files.mode = Filing.SAVE
        state.cockpit.scene = 0x7F
        state.cockpit.isLive = false
        rules.filing.pass(ENTER)
        state.files.mode = open.first
        state.cockpit.scene = open.second
        state.cockpit.isLive = open.third
        assertNull(rules.filing.notice)
        screen.leave()
        val heard = Heard()
        return Player(lasting = lasting, heard = heard, made = FlightScreen(Original.program, Recorded.scenery, LAST, lasting, heard)).also { it.rules.timeControl.pause() }
    }

    private fun assertSameGame(expected: Player, found: Player, what: String) {
        // Which file was the last, and how its name ends, only the other way changes.
        val files = (0x55B9..0x55BD) + (0x5BDB..0x5BF4)
        val (a, b) = listOf(expected, found).map { player -> player.state.world.data.copyOf().also { for (at in files) it[at] = 0 } }
        assertEquals(emptyList(), a.indices.filter { a[it] != b[it] }.map { "DS:${it.toString(16)} ${a[it]} ${b[it]}" }.take(20), what)
        for ((one, other) in expected.state.things zip found.state.things) {
            assertEquals(one.flag, other.flag, "$what, thing ${one.slot}")
            assertContentEquals(one.bytes, other.bytes, "$what, thing ${one.slot}")
        }
        assertEquals(expected.state.dice.a to expected.state.dice.b, found.state.dice.a to found.state.dice.b, what)
        assertContentEquals(expected.screen.shown.pixels, found.screen.shown.pixels, what)
        assertContentEquals(expected.screen.shown.palette.argb(), found.screen.shown.palette.argb(), what)
    }

    private fun flight() = Player.out().alone()
    private fun fight() = Player.out().apply {
        hunter(3000)
        go(40)
    }
    private fun outside() = flight().press(Key.F1, Key.F1, 0xC3).go(10).also { assertEquals(Look.OUTSIDE, it.state.world.look) }

    @Test fun goesOnTheSame() {
        for ((what, make) in mapOf("flight" to ::flight, "fight" to ::fight, "outside, fast" to ::outside, "port" to { Player() })) {
            val player = make()
            val found = again(assertNotNull(player.kept(), what))
            val expected = player.savedAndLoaded()
            assertEquals(player.state.now, found.state.now, what)
            // Nobody is shot before he looks.
            found.go(10)
            expected.go(10)
            assertEquals(player.state.now, found.state.now, what)
            assertTrue(found.state.time.isPaused)
            for (one in listOf(expected, found)) one.press(0xC1).go(200)
            assertSameGame(expected, found, what)
            assertTrue(found.state.now > player.state.now, what)
        }
    }

    /** The game that is kept goes on as if nothing were. */
    @Test fun keepingChangesNothing() {
        val (one, other) = listOf(fight(), fight())
        repeat(60) {
            one.go()
            other.go().screen.keep()
        }
        assertSameGame(one, other, "a fight")
    }

    private fun ways(): Map<String, () -> Player> {
        val inPort = mapOf(
            "stars" to listOf(Key.F2), "system" to listOf(Key.F2, 0xF6), "galaxy" to listOf(Key.F2, 0xFA), "orbits" to listOf(Key.F2, Key.F2), "desk" to listOf(Key.F4),
            "market" to listOf(Key.F4, '2'.code), "board" to listOf(Key.F4, '3'.code), "yard" to listOf(Key.F4, '4'.code), "preferences" to listOf(Key.ESCAPE, Key.ESCAPE),
            "files" to listOf(Key.ESCAPE, Key.ESCAPE, F8), "a name" to listOf(Key.ESCAPE, Key.ESCAPE, F8, Filing.NAME_KEY), "paused" to listOf(Key.ESCAPE),
        ).mapValues { (_, keys) -> { Player().press(*keys.toIntArray()).go(3) } } + (1..7).associate { n -> "status $n" to { Player().press(*IntArray(n) { Key.F3 }).go(3) } }
        return inPort + mapOf(
            "radio" to { flight().press(Key.F4).go(3) }, "map in space" to { flight().press(Key.F2).go(3) },
            "map from outside" to { outside().press(Key.F2).go(3) }, "status, seen behind" to { flight().press(Key.F1, Key.F3).go(3) },
        )
    }

    @Test fun fromEveryPage() {
        for ((what, make) in ways()) {
            val player = make()
            val look = player.state.world.look
            val found = again(assertNotNull(player.kept(), what)).go()
            val state = found.state
            assertEquals(Middle.VIEW, state.panel.screen, what)
            assertTrue(state.cockpit.isOpen, what)
            assertEquals(look, state.world.look, what)
            assertEquals(0, state.files.mode, what)
            assertFalse(state.desk.isOpen || state.desk.isRadioOn || state.status.isOpen, what)
            assertTrue(state.time.isPaused, what)
            assertFalse(found.screen.isAnyTap || found.screen.isTyping, what)
            assertContains(listOf(Hands.FLIGHT, Hands.OUTSIDE), found.screen.hands, what)
            for (n in 0..15) assertEquals(player.state.panel.ink(n), state.panel.ink(n), "$what, colour $n of the panel")
            found.press(0xC1).go(200)
            // Each page opens again.
            for (key in listOf(Key.F2, Key.F3, Key.F4, Key.F1)) found.press(key).go(2)
        }
    }

    /** A scene is in no save of the original: the game is as it was within the second before. */
    private fun beforeTheScene(player: Player, isScene: () -> Boolean) {
        val times = ArrayDeque<Long>()
        fun note() { times.addLast(player.state.now); if (times.size > 27) times.removeFirst() }
        var n = 0
        while (!isScene()) {
            check(n++ < 9000) { "no scene" }
            note()
            if (player.state.time.pace == TimeWords.NORMAL) player.press(0xC2) else player.go()
        }
        val before = times.toList()
        var seen = 0
        while (isScene() && seen++ < 60) {
            val kept = again(assertNotNull(player.kept()))
            assertContains(before, kept.state.now)
            assertFalse(kept.doing == Doing.JUMPING || kept.doing in Doing.FIRST_STAGE..Doing.LAST_STAGE, kept.doing.toString(16))
            player.go()
        }
        assertTrue(seen > 3, "$seen")
    }

    @Test fun inAJump() {
        val player = Player().away()
        val star = player.neighbour()
        player.rules.jumps.choose(star)
        player.state.panel.jumpChosen = 1
        player.go(30)
        val now = player.state.now
        player.press(JUMP)
        assertEquals(Doing.JUMPING, player.doing)
        // So the copy was made before the key.
        val kept = again(assertNotNull(player.kept()))
        assertEquals(Doing.BY_HAND, kept.doing)
        assertNotEquals(star.number.bits, kept.state.here.star)
        assertTrue(now - kept.state.now in 0..26L * STEP, "${now - kept.state.now}")
    }

    @Test fun whileDocking() {
        val player = Player(0x201).launch()
        // The way out: the berth is what was before.
        assertContains(Doing.FIRST_STAGE..Doing.LAST_STAGE, player.doing)
        assertEquals(Doing.BERTHED, again(assertNotNull(player.kept())).doing)
        player.until("the flight") { player.doing == Doing.BY_HAND }
        val state = player.state
        state.ship.fitted = state.ship.fitted or (1 shl AUTOPILOT)
        state.world.target = checkNotNull(state.world.station).slot
        player.alone().hold(60, 0x1C).go(100)
        repeat(3) { if (player.doing != Doing.AUTOPILOT) player.press(Player.ENGINE) }
        beforeTheScene(player) { player.doing in Doing.FIRST_STAGE..Doing.LAST_STAGE }
    }

    /** Another game was loaded: what is left of the one before is not kept for it. */
    @Test fun afterLoading() {
        val player = flight()
        player.state.career.money = 11
        player.savedAndLoaded()
        player.state.career.money = 22
        player.go(26)
        player.press(Key.ESCAPE).press(Key.ESCAPE, F7).press(0x80 + player.rules.filing.rows.indexOfFirst { it.size > 0 })
        assertEquals(11, player.state.career.money)
        player.state.world.state = Doing.JUMPING
        assertEquals(11, player.kept()?.let(::again)?.state?.career?.money ?: 11)
    }

    @Test fun deadOrInPrison() {
        val player = Player(0x201)
        player.go(30).crash()
        player.go(2)
        assertEquals(Doing.GONE, player.doing)
        assertNull(player.kept())
        player.until("the stone") { player.screen.isAnyTap }
        assertNull(player.kept())
        val prisoner = Player().go(30)
        prisoner.state.law.fine = 5000
        prisoner.press(Key.F4, '1'.code)
        assertTrue(prisoner.screen.isAnyTap)
        assertNull(prisoner.kept())
    }

    @Test fun thePreferencesStay() {
        val player = Player()
        val dust = player.state.preferences.hasDust
        player.state.preferences.hasDust = !dust
        player.state.files.path = "C:\\FRONTIER\\"
        player.state.files.lastFile = "KATE._07"
        player.state.files.lastSize = 7000
        val lasting = Lasting(SaveFolder())
        val found = again(assertNotNull(player.kept()), lasting)
        assertEquals(!dust, found.state.preferences.hasDust)
        assertEquals("C:\\FRONTIER\\", found.state.files.path)
        assertEquals("KATE._07" to 7000, found.state.files.lastFile to found.state.files.lastSize)
        // And in the game after it.
        found.screen.leave()
        val next = Player(lasting = lasting)
        assertEquals(!dust, next.state.preferences.hasDust)
        assertEquals("KATE._07", next.state.files.lastFile)
    }

    @Test fun itIsNoSave() {
        val folder = SaveFolder()
        val player = Player(lasting = Lasting(folder))
        val last = player.state.files.lastFile to player.state.files.lastSize
        val ending = player.state.files.ending
        val found = again(assertNotNull(player.kept()), player.lasting)
        assertEquals(emptyMap(), folder.files.toMap())
        for (one in listOf(player, found)) {
            assertEquals(last, one.state.files.lastFile to one.state.files.lastSize)
            assertEquals(ending, one.state.files.ending)
        }
        found.press(Key.ESCAPE, Key.ESCAPE, F7)
        assertTrue(found.rules.filing.rows.none { it.size > 0 })
    }

    @Test fun aKeptGameThatIsBad() {
        val player = Player()
        val good = assertNotNull(player.kept())
        fun isRefused(kept: KeptGame): Boolean {
            val lasting = Lasting(SaveFolder())
            val before = Player(lasting = lasting).also { it.screen.leave() }.state.files.path
            return (FlightScreen.resume(Original.program, Recorded.scenery, kept, lasting) == null).also { if (it) assertEquals(before, Player(lasting = lasting).state.files.path) }
        }
        assertFalse(isRefused(good))
        assertTrue(isRefused(KeptGame(good.lasting, ByteArray(0))))
        assertTrue(isRefused(KeptGame(good.lasting, good.save.copyOf(good.save.size - 2))))
        for (size in listOf(0, good.lasting.size - 1, good.lasting.size + 1)) assertTrue(isRefused(KeptGame(good.lasting.copyOf(size), good.save)), "$size")
        // A tune that is none is what the pages of saves are asked for too.
        val save = assertNotNull(SaveFile.read(good.save))
        val at = 0x53A3 - 0x1FC1
        save.globals[at] = 99
        save.globals[at + 1] = 0
        assertTrue(isRefused(KeptGame(good.lasting + 0, save.write())))
        assertTrue(isRefused(KeptGame(good.lasting, save.write())))
    }

    private companion object {
        const val LAST = 0x501
        const val ENTER = 0x0D
        const val F7 = 0xF7
        const val F8 = 0xF8
        /** Of the clock in one pass at the normal pace, and more. */
        const val STEP = 3000
    }
}
