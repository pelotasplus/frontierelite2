package dev.pelotasplus.frontier

import dev.pelotasplus.frontier.Heard.Call
import dev.pelotasplus.frontier.audio.Adlib
import dev.pelotasplus.frontier.audio.Effect
import dev.pelotasplus.frontier.audio.Slots
import dev.pelotasplus.frontier.audio.Tune
import dev.pelotasplus.frontier.audio.Writes
import dev.pelotasplus.frontier.audio.loudness
import dev.pelotasplus.frontier.draw.view.Opening
import dev.pelotasplus.frontier.game.End
import dev.pelotasplus.frontier.game.GameBoard
import dev.pelotasplus.frontier.game.NewGame
import dev.pelotasplus.frontier.game.Rules
import dev.pelotasplus.frontier.rules.*
import dev.pelotasplus.frontier.rules.careers.Ranks
import dev.pelotasplus.frontier.rules.files.Filing
import dev.pelotasplus.frontier.screens.Input
import dev.pelotasplus.frontier.screens.Key
import dev.pelotasplus.frontier.screens.Next
import dev.pelotasplus.frontier.screens.StartScreen
import kotlin.test.*

/** The sounds that no recording asks for, each by what the player does, or by its rule alone. */
internal class SoundsTest : Living() {
    private val asked = Reference.stream("asked", "step7").toList()

    private fun effect(n: Int) = Call(Heard.EFFECT, listOf(n))
    private fun tune(n: Int) = Call(Heard.TUNE, listOf(n))
    private val endTune = Call(Heard.END_TUNE, emptyList())
    private val cutTune = Call(Heard.CUT_TUNE, emptyList())
    private val endEffects = Call(Heard.END_EFFECTS, emptyList())

    private fun List<Call>.music() = filter { it.slot in setOf(Heard.TUNE, Heard.END_TUNE, Heard.CUT_TUNE) }

    // ------------------------------------------------------------- the opening and the end

    private fun opening(heard: Heard, isEndless: Boolean = false) =
        StartScreen(Original.program, Recorded.scenery, Opening(Original.program, Recorded.scenery), heard, isEndless)

    @Test fun theOpening() {
        val heard = Heard()
        val screen = opening(heard)
        assertEquals(listOf(tune(Tune.OPENING)), heard.take())
        while (screen.clock < Opening.CHOICE) {
            assertEquals(emptyList(), heard.take(), "${screen.clock}")
            screen.pass(Input(), 2)
        }
        assertEquals(listOf(endTune), heard.take())
        screen.pass(Input(), 2)
        assertEquals(listOf(endTune), heard.take(), "In each picture with the choice.")
        while (screen.clock >= Opening.CHOICE) {
            heard.take()
            screen.pass(Input(), 2)
        }
        assertEquals(listOf(tune(Tune.OPENING)), heard.take())
    }

    /** A key shows the choice at once; in the first picture with the logo the tune goes on. */
    @Test fun aKeyEndsTheTuneOfTheOpening() {
        val heard = Heard()
        val screen = opening(heard)
        screen.pass(Input(), 2)
        heard.take()
        screen.pass(Input(keys = listOf(Key.OTHER)), 2)
        assertEquals(emptyList(), heard.take())
        screen.pass(Input(), 2)
        assertEquals(listOf(endTune), heard.take())
    }

    @Test fun endlessMusicGoesOnInTheOpening() {
        val heard = Heard()
        opening(heard, isEndless = true).pass(Input(), 2)
        assertEquals(emptyList(), heard.take())
    }

    @Test fun aGameEndsTheTune() {
        val player = Player()
        assertEquals(endTune, player.heard.take().first())
        player.crash()
        player.until("the stone") { player.screen.game.end == End.WRECK }
        assertEquals(endTune, player.heard.take().last())
        player.go(5)
        assertEquals(emptyList(), player.heard.take())
    }

    /** F10 leads to the opening, and that has a tune of its own. */
    @Test fun leavingEndsNoTune() {
        val player = Player()
        player.heard.take()
        assertSame(Next.Leave, player.screen.leave())
        assertEquals(emptyList(), player.heard.take())
    }

    // ------------------------------------------------------------- tunes in a game

    private fun rules(heard: Slots = Heard()) = Rules(State.of(Original.program), Recorded.scenery, sounds = heard).also { NewGame(it).apply { first() }.start(1) }

    @Test fun aPromotion() {
        val heard = Heard()
        val rules = rules(heard)
        for (side in listOf(Ranks.FEDERATION, Ranks.EMPIRE)) {
            assertTrue(rules.ranks.promote(side, 1000))
            assertEquals(listOf(effect(Effect.MESSAGE), tune(Tune.HONOUR)), heard.take())
            assertFalse(rules.ranks.promote(side, 0))
            assertEquals(emptyList(), heard.take())
            assertTrue(rules.ranks.promote(side, -1000))
            assertEquals(listOf(effect(Effect.MESSAGE)), heard.take(), "A lower rank is no honour.")
        }
    }

    @Test fun aMedal() {
        val heard = Heard()
        val rules = rules(heard)
        rules.ranks.promote(Ranks.FEDERATION, 0, 1)
        assertEquals(listOf(effect(Effect.MESSAGE), tune(Tune.HONOUR)), heard.take())
        rules.ranks.promote(Ranks.FEDERATION, 0, 1)
        assertEquals(emptyList(), heard.take(), "Nobody has it twice.")
    }

    @Test fun afterAJump() {
        for ((music, after) in listOf(true to true, true to false, false to true)) {
            val player = Player().alone().leaves()
            player.state.preferences.hasMusic = music
            player.state.preferences.hasMusicAfterJumps = after
            player.heard.take()
            player.jumps(player.neighbour().number.bits)
            val calls = player.heard.take()
            assertEquals(1, calls.count { it == effect(Effect.JUMP) })
            assertEquals(if (music && after) listOf(tune(Tune.ANY_OF_SIX)) else emptyList(), calls.music())
        }
    }

    @Test fun thePolice() {
        for (isOn in listOf(true, false)) {
            val player = Player(0x201).alone().launch().go(20).press(Player.ENGINE).apply { until("the flight") { doing == Doing.BY_HAND } }
            player.state.preferences.hasMusicInFights = isOn
            // Their switch alone counts here, unlike in an attack.
            player.state.preferences.hasMusic = false
            player.heard.take()
            player.hold(1, Cockpit.SPACE)
            assertTrue(player.state.law.isPoliceCalled)
            val calls = player.heard.take()
            assertTrue(effect(Effect.CALL) in calls)
            assertEquals(listOf(if (isOn) tune(Tune.ANY_OF_SIX) else endTune), calls.music())
        }
    }

    @Test fun dockingByAutopilot() {
        for ((isOn, plays) in listOf(true to -1, false to -1, true to Tune.DOCKING)) {
            val player = Player().alone().leaves()
            player.state.preferences.hasMusicForDocking = isOn
            player.state.files.tune = plays
            player.heard.take()
            player.docks()
            assertEquals(if (isOn && plays < 0) listOf(tune(Tune.DOCKING)) else emptyList(), player.heard.take().music().filter { it.slot == Heard.TUNE })
        }
    }

    // ------------------------------------------------------------- the preferences

    private class Page(val rules: Rules) {
        val state = rules.state
        val switches = rules.filing.switches

        /** Such a switch before the key. */
        fun key(key: Int) = assertTrue(switches.key(key))
    }

    @Test fun eachPreference() {
        val heard = Heard()
        val page = Page(rules(heard))
        val pre = page.state.preferences
        fun check(key: Int, whenOff: List<Call>, whenOn: List<Call>, isOn: () -> Boolean) {
            for (n in 0..1) {
                page.key(key)
                assertEquals(if (isOn()) whenOn else whenOff, heard.take(), "${key.toString(16)}: ${isOn()}")
            }
        }
        page.state.loop.isWindy = true
        check(0x8A, listOf(endEffects), emptyList()) { pre.hasEffects }
        assertFalse(page.state.loop.isWindy)
        page.state.loop.isWindy = true
        check(0xA4, emptyList(), emptyList()) { pre.hasWind }
        assertFalse(page.state.loop.isWindy)
        check(0xA5, emptyList(), emptyList()) { pre.hasMusicAfterJumps }
        check(0xA6, emptyList(), emptyList()) { pre.hasMusicForDocking }
        check(0xA7, emptyList(), emptyList()) { pre.hasMusicInFights }
        check(0x8E, emptyList(), emptyList()) { pre.hasBeeps }
        check(0x8D, emptyList(), emptyList()) { pre.hasEngineSound }
        check(0xA8, emptyList(), emptyList()) { pre.hasBerthSound }
        check(0x8C, listOf(endTune), listOf(tune(Tune.ANY))) { pre.isMusicEndless }
        assertFalse(pre.isMusicEndless)
        check(0x8B, listOf(endTune), emptyList()) { pre.hasMusic }
        pre.isMusicEndless = true
        check(0x8B, emptyList(), emptyList()) { pre.hasMusic }
        val board = GameBoard(page.state)
        for (isEndless in listOf(false, true)) for (n in 0..7) {
            pre.isMusicEndless = isEndless
            val again = if (isEndless) listOf(tune(Tune.ANY)) else emptyList()
            // The one that plays goes off; another one, or one of them while none plays.
            page.state.files.tune = n
            check(0x91 + n, listOf(cutTune) + again, emptyList()) { board.isAllowed(n) }
            page.state.files.tune = (n + 1) % 8
            check(0x91 + n, emptyList(), emptyList()) { board.isAllowed(n) }
            page.state.files.tune = -1
            check(0x91 + n, emptyList(), again) { board.isAllowed(n) }
        }
    }

    /** A list of calls does not see that the driver forgets the tune when it is cut. */
    private class Playing {
        val state = State.of(Original.program)
        val adlib = Adlib(Original.program, GameBoard(state))
        val rules = Rules(state, Recorded.scenery, sounds = adlib).also { NewGame(it).apply { first() }.start(1) }
        val writes = Writes().also(adlib::start)
        fun ticks(n: Int): Int {
            writes.clear()
            repeat(n) { adlib.tick(writes) }
            return writes.size
        }
    }

    @Test fun aTuneSwitchedOffIsFollowed() = with(Playing()) {
        adlib.tune(3)
        state.preferences.isMusicEndless = true
        assertTrue(ticks(100) > 0)
        assertTrue(rules.filing.switches.key(0x91 + 3))
        assertTrue(state.files.tune in (0..7) - 3, "${state.files.tune}")
        val written = ticks(400)
        assertTrue(written > 100, "$written of tune ${state.files.tune}")
    }

    @Test fun aLoadedTunePlays() = with(Playing()) {
        state.files.tune = 4
        val save = state.toSave()
        adlib.tune(2)
        ticks(100)
        state.take(save)
        rules.goOn()
        assertEquals(4, state.files.tune)
        assertTrue(ticks(400) > 100)
    }

    // ------------------------------------------------------------- the engine and the models

    @Test fun theHum() {
        val heard = Heard()
        val rules = rules(heard)
        val state = rules.state
        heard.take()
        val hums = asked.filter { it.text("kind") == "hum" }
        assertEquals(400, hums.size)
        for (case in hums) {
            val given = case.list("in")
            state.ship.push = IntArray(3) { given[it].bits }
            state.preferences.hasEngineSound = given[3].text == "true"
            state.files.tune = given[4].bits
            state.notes.isPushing = false
            rules.ourShip.hums(state.ship)
            val wanted = if (case.has("out")) listOf(Call(Heard.HUM, case.ints("out").toList())) else emptyList()
            assertEquals(wanted, heard.take(), "${case.json}")
            assertEquals(wanted.isNotEmpty(), state.notes.isPushing, "${case.json}")
        }
        val ends = asked.filter { it.text("kind") == "ends" }
        assertEquals(256, ends.size)
        for (case in ends) {
            state.world.data[NOTES] = case.ints("in")[0].toByte()
            rules.ourShip.falls()
            val (told, left) = case.list("out")
            assertEquals(if (told is kotlinx.serialization.json.JsonNull) emptyList() else listOf(Call(Heard.HUM, told.numbers().toList())), heard.take(), "${case.json}")
            assertEquals(left.bits, state.world.data[NOTES].toInt() and 0xFF)
        }
    }

    @Test fun howLoudAModelIs() {
        val cases = asked.filter { it.text("kind") == "model" }
        assertEquals(530, cases.size)
        for (case in cases) {
            val (x, y, z) = case.ints("in")
            assertEquals(if (case.has("out")) case.int("out") else null, loudness(x, y, z), "${case.json}")
        }
    }

    private companion object {
        const val NOTES = 0x2056
    }
}
