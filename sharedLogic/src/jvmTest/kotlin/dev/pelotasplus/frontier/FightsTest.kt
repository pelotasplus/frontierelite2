package dev.pelotasplus.frontier

import dev.pelotasplus.frontier.data.SaveFile
import dev.pelotasplus.frontier.draw.view.Look
import dev.pelotasplus.frontier.galaxy.SpaceObject
import dev.pelotasplus.frontier.game.End
import dev.pelotasplus.frontier.game.Game
import dev.pelotasplus.frontier.game.Lasting
import dev.pelotasplus.frontier.rules.*
import dev.pelotasplus.frontier.rules.files.Filing
import dev.pelotasplus.frontier.rules.files.Health
import dev.pelotasplus.frontier.rules.files.SaveFolder
import dev.pelotasplus.frontier.screens.Input
import dev.pelotasplus.frontier.screens.Key
import dev.pelotasplus.frontier.screens.Next
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

/** Fights, the police and the end of the ship as the player meets them, by keys, clicks and what a saved game holds. */
class FightsTest {
    private val Player.rules get() = screen.game.rules

    /** Out of the station at Lave and a little away, with nobody after us yet. */
    private fun out(clock: Int? = null) = Player(0x201).alone().also { if (clock != null) it.state.world.clock = clock }.launch().go(20).press(Player.ENGINE).apply {
        until("the flight") { doing == Doing.BY_HAND }
        until("silence") { shown == null }
        isLeftAlone = false
    }

    /** Somebody after us, so far ahead. */
    private fun Player.hunter(metres: Int, kind: Int = 7) = checkNotNull(rules.shipyard.make(kind)).also {
        val nose = state.ship.column(AHEAD)
        it.space = state.ship.space
        it.turning = state.ship.turning
        it.goal = state.world.ship
        it.owner = 0xFB
        it.order = Order.NEW_AIM
        it.putPlaces(0x2C, LongArray(3) { n -> state.ship.place[n] + metres * 1000L * nose[n] / 0x7FFF })
        it.speed = state.ship.speed
        it.put8(0xA8, BEAM)
    }

    private fun Player.offences() = state.said.map { it.text }

    /** The guns of the ship at the start ahead, a click for the target, and Space. */
    @Test fun aFightFromTheKeys() {
        val player = out()
        val hunter = player.hunter(1500)
        val score = player.state.career.score
        hunter.hull = 1
        hunter.shield = 0
        player.go()
        player.clickOn(hunter)
        assertEquals(hunter.slot, player.state.world.target)
        while (player.state.world.look != Look.AHEAD) player.press(Key.F1)
        player.until("his end", 400) { player.hold(1, Cockpit.SPACE); hunter.flag == 0 || hunter.mover != ANOTHERS || hunter.order >= Order.BURST }
        assertTrue(player.state.career.score > score, "no point for him")
        assertTrue(player.state.notes.hasFired)
        assertEquals(0, player.state.world.target)
    }

    @Test fun missilesByTheKeys() {
        val player = out()
        val state = player.state
        // Who sees a missile come shakes it off; so near he can not.
        val hunter = player.hunter(400, 3)
        val hull = hunter.hull
        state.world.target = hunter.slot
        if (!state.cockpit.areWeaponsShown) player.press(Key.F5)
        assertTrue(state.cockpit.areWeaponsShown)
        val ship = state.ship
        val before = ship.i32(0xAC)
        val pylon = (0..3).first { ship.u8(0xAC + it) != 0 }
        val table = Original.program["el2m03"]
        player.click(table.u16(0x7B6 + 4 * pylon), table.u16(0x7B8 + 4 * pylon)).go()
        assertEquals(pylon + 1, state.cockpit.armed)
        val room = state.hold.room
        player.press('m'.code)
        assertEquals(0, ship.u8(0xAC + pylon))
        assertEquals(before and (0xFF shl 8 * pylon).inv(), ship.i32(0xAC))
        assertEquals(room + 1, state.hold.room)
        assertEquals(0, state.cockpit.armed)
        val missile = state.things.single { it.flag != 0 && it.order == Order.MISSILE }
        assertEquals(hunter.slot, missile.goal)
        player.until("the hit", 800) { missile.flag == 0 || missile.order != Order.MISSILE }
        assertTrue(hunter.hull < hull, "he was missed")
    }

    /** In fast time and without a shot: the attack ends the fast time, and then the ship is lost. */
    @Test fun deathToTheStone() {
        val player = out()
        val state = player.state
        player.hunter(60_000)
        player.press(0xC3)
        assertTrue(state.time.pace != TimeWords.NORMAL)
        player.until("the attack", 3000) { player.shown == UNDER_ATTACK }
        assertEquals(TimeWords.NORMAL, state.time.pace)
        state.ship.shield = 0
        state.ship.hull = 100
        // One alone may circle around us for ever.
        var passes = 0
        player.until("the end", 9000) { if (passes++ % 300 == 0) player.hunter(2000); player.doing == Doing.GONE }
        assertEquals(Look.OUTSIDE, state.world.look)
        player.until("the wreck to be left", 200) { player.screen.game.end == End.WRECK }
        assertSame(Next.Stay, player.last)
        player.go(200)
        assertTrue(player.screen.shown.pixels.count { it.toInt() != 0 } > 2000, "no stone")
        player.until("the opening", 400) { player.last === Next.Leave }
    }

    @Test fun theCapsuleBringsUsHome() {
        val player = out()
        val state = player.state
        state.ship.fitted = state.ship.fitted or (1 shl 0x1B)
        state.career.money = 98765
        val port = checkNotNull(state.world.station)
        player.hunter(3000)
        state.ship.shield = 0
        state.ship.hull = 1
        player.until("the hit", 3000) { state.ship.model == 0x12 }
        assertTrue(player.doing != Doing.GONE)
        player.alone()
        state.world.target = port.slot
        repeat(3) { if (player.doing != Doing.AUTOPILOT) player.press(Player.ENGINE) }
        assertEquals(Doing.AUTOPILOT, player.doing)
        player.until("the berth", 9000, 0xC2) { player.doing == Doing.BERTHED }
        player.go(3)
        assertEquals(0x20 to 2, state.ship.model to state.ship.drive)
        assertTrue(state.career.money in 98765 - 40..<98765, "${state.career.money}")
        assertEquals(1, state.things.count { it.flag != 0 && it.mover == 3 })
        // The door waits for the capsule that is no more, until its time is up.
        player.until("the start", 3000) { player.launch(); state.world.state in Doing.FIRST_STAGE..Doing.LAST_STAGE }
    }

    private fun Player.spared() = also {
        state.ship.shield = state.ship.shieldMost
        state.ship.hull = 5000
    }

    @Test fun aShotBesideTheStation() {
        val player = out()
        val state = player.state
        val port = checkNotNull(state.world.station)
        state.ship.fitted = state.ship.fitted or (1 shl 0x15)
        assertEquals(0, state.law.fine)
        player.hold(1, Cockpit.SPACE)
        assertEquals(6000, state.law.fine)
        assertTrue(state.law.isPoliceCalled)
        assertSame(port, state.policeStation)
        assertEquals(FIRST_FINE, player.go().shown)
        player.until("the police", 3000) { player.spared(); state.things.any { it.flag != 0 && it.mover == ANOTHERS && it.owner == POLICE } }
        assertTrue(state.law.policeOut != 0)
        state.world.target = port.slot
        repeat(3) { if (player.doing != Doing.AUTOPILOT) player.press(Player.ENGINE) }
        player.until("the berth", 9000) { player.spared(); player.doing == Doing.BERTHED }
        player.go(3).launch()
        assertEquals(End.PRISON, player.screen.game.end)
        assertTrue(player.screen.shown.pixels.count { it.toInt() != 0 } > 2000, "no prison")
    }

    /** The first shot of a day is one offence, however long the trigger is held; on another day it is one again. */
    @Test fun noFineTwice() {
        // Shortly before midnight; the clock is set in the berth, for the station is where the clock says.
        val way = -out(0).state.world.clock
        val player = out(way - 200_000)
        player.hold(50, Cockpit.SPACE)
        assertEquals(6000, player.state.law.fine)
        val day = player.state.world.day
        player.until("the next day", 100) { player.spared(); player.state.world.day != day }
        player.go()
        assertFalse(player.state.notes.hasFired)
        player.spared().hold(5, Cockpit.SPACE)
        assertEquals(12_000, player.state.law.fine)
    }

    private val saves = Reference.head("saves", "step4").list("cases").map { Case(it.obj) }
    private fun saved(name: String) = saves.first { it.name == name }.bytes("file")

    @Test fun theHuntersOfASave() {
        for (name in listOf("0OWN2._01", "0OWN5._01")) {
            val player = Player(0x401, Lasting(SaveFolder(mapOf(name to saved(name))))).press(0x82)
            assertEquals(0, player.state.files.mode, name)
            assertTrue(player.hunters.isNotEmpty(), "$name: nobody hunts")
            repeat(500) { player.spared().go() }
            assertNull(player.screen.game.end, name)
        }
    }

    private fun loaded(save: SaveFile) = Game(Original.program, Recorded.scenery, 1) { NoScreens }.also {
        it.state.take(save)
        it.rules.goOn()
        it.state.files.mode = 0
        // The key that leads back to the cockpit turns an open one to the next view.
        it.state.world.look = Look.AHEAD
    }

    private fun Game.sum() = state.snapshot()

    /** A missile under way, a wreck, the police out and a hunter: the same as before, and it goes on as it would have. */
    @Test fun aSaveInTheMiddleOfAFight() {
        val player = out()
        val state = player.state
        player.hold(1, Cockpit.SPACE)
        player.until("the police", 3000) { player.spared(); state.law.policeOut != 0 }
        val hunter = player.hunter(5000)
        val lost = player.hunter(900)
        state.world.target = hunter.slot
        assertTrue(player.rules.missiles.launch(state.ship, 1, hunter.slot))
        lost.shield = 0
        lost.hull = 1
        player.rules.damage.hurt(lost, 500, hunter.slot)
        player.spared().go(2)
        assertTrue(state.things.any { it.flag != 0 && it.order == Order.MISSILE } && state.things.any { it.flag != 0 && it.order == Order.BURST })
        val save = assertNotNull(SaveFile.read(state.toSave().write()))
        assertNull(Health(Original.program).trouble(save))
        val one = loaded(save)
        val other = loaded(assertNotNull(SaveFile.read(one.state.toSave().write())))
        assertContentEquals(one.sum(), other.sum())
        fun fight(game: Game) = repeat(100) { game.pass(Input(held = if (it % 3 == 0) setOf(Cockpit.SPACE) else emptySet()), 2) }
        fight(one)
        fight(other)
        assertContentEquals(one.sum(), other.sum(), "the same file leads elsewhere")
        assertNull(one.end)
    }

    /** The police were called and the station is no more: after a jump, and in a file that names an empty slot. */
    @Test fun aStationThatIsGone() {
        val player = out()
        val state = player.state
        player.hold(1, Cockpit.SPACE)
        assertTrue(state.law.isPoliceCalled)
        state.events(1, state.ship)
        assertFalse(state.law.isPoliceCalled)
        state.law.isPoliceCalled = true
        val empty = state.things.first { it.flag == 0 && it.slot > 0 }
        state.policeStation = empty
        assertEquals("DS:516b: no station sends the police", Health(Original.program).trouble(state.toSave()))
        state.law.isPoliceCalled = false
        state.law.policeOut = 0
        assertNull(Health(Original.program).trouble(state.toSave()))
    }

    @Test fun aFineForWhoCannotPay() {
        val player = Player(0x201)
        val state = player.state
        state.career.money = 0
        state.events(5, state.ship)
        assertTrue(state.law.fine in listOf(10, 20, 30, 40), "${state.law.fine}")
        assertEquals(LANDING_FINED, player.go(2).shown)
    }

    /** Its ship is hit in the first pass that is played. */
    @Test fun lostAsItIsLoaded() {
        val player = out()
        val state = player.state
        assertTrue(player.rules.missiles.launch(state.ship, 1, state.ship.slot))
        val missile = state.things.single { it.flag != 0 && it.order == Order.MISSILE }
        missile.goalInTheEnd = 0
        missile.put16(0x74, 5)
        missile.putPlaces(0x2C, state.ship.place)
        missile.speed = state.ship.speed
        state.ship.shield = 0
        state.ship.hull = 1
        state.time.thoughtAt = state.world.clock - 0x20000
        val file = state.toSave().write()
        val again = Player(0x401, Lasting(SaveFolder(mapOf("LOST._01" to file)))).press(0x82)
        again.until("the end", 5) { again.doing == Doing.GONE }
        again.until("the wreck to be left", 200) { again.screen.game.end == End.WRECK }
    }

    /** Space held all the way into the hall, at the desk and out again: nothing in the hall is hit. */
    @Test fun heldThroughDocking() {
        val player = out()
        val state = player.state
        val port = checkNotNull(state.world.station)
        state.ship.fitted = state.ship.fitted or (1 shl 0x15)
        state.notes.hasFired = true
        state.world.target = port.slot
        repeat(3) { if (player.doing != Doing.AUTOPILOT) player.press(Player.ENGINE) }
        player.alone()
        var most = 0
        while (player.doing != Doing.BERTHED) {
            player.hold(1, Cockpit.SPACE)
            check(most++ < 9000) { "never there: ${player.doing}" }
        }
        fun hulls() = state.things.filter { it.flag != 0 && it.mover == ANOTHERS }.map { it.slot to it.hull }
        val before = hulls()
        val fine = state.law.fine
        player.hold(30, Cockpit.SPACE)
        player.press(Key.F4)
        assertTrue(state.desk.isOpen)
        player.hold(30, Cockpit.SPACE)
        assertEquals(before, hulls())
        assertEquals(fine, state.law.fine)
        state.law.fine = 0
        player.pass(Input(keys = listOf('1'.code), held = setOf(Cockpit.SPACE)))
        player.hold(200, Cockpit.SPACE)
        assertNull(player.screen.game.end)
    }

    /** Space is a letter, or an answer, and no shot. */
    @Test fun nobodyShootsWhileAsked() {
        val player = out()
        val state = player.state
        fun isQuiet(what: String) {
            repeat(5) { player.pass(Input(held = setOf(Cockpit.SPACE))) }
            assertFalse(state.notes.hasFired, what)
        }
        player.press(Key.ESCAPE)
        if (state.files.mode == 0) player.press(Key.ESCAPE)
        assertEquals(Filing.PREFERENCES, state.files.mode)
        player.press(SAVE, NAME)
        assertTrue(player.screen.isTyping)
        isQuiet("a name")
        player.press('A'.code, ENTER)
        assertFalse(player.screen.isTyping)
        player.rules.filing.notice = dev.pelotasplus.frontier.rules.files.Notice(Filing.DELETING, "A".encodeToByteArray())
        isQuiet("a notice")
        player.rules.filing.notice = null

        // On the ground the ship lies in the open, and there the trigger is asked at the desk, too.
        val landed = Player(0x101)
        landed.asked()
        assertNotNull(landed.screen.wanted)
        repeat(5) { landed.pass(Input(held = setOf(Cockpit.SPACE))) }
        assertFalse(landed.state.notes.hasFired, "the policeman's letter")
    }

    /** On the ground the trigger is asked, whatever screen is open. Space that is held since a name was written is no shot. */
    @Test fun spaceInAName() {
        val player = Player(0x101)
        fun space(passes: Int, vararg keys: Int) = repeat(passes) { player.pass(Input(keys = keys.toList(), held = setOf(Cockpit.SPACE))) }
        player.press(Key.ESCAPE)
        if (player.state.files.mode == 0) player.press(Key.ESCAPE)
        player.press(SAVE, NAME)
        assertTrue(player.screen.isTyping)
        space(1, ' '.code)
        space(1, 'A'.code)
        space(1, ENTER)
        assertFalse(player.screen.isTyping)
        space(5)
        assertFalse(player.state.notes.hasFired)
        player.go()
        space(1)
        assertTrue(player.state.notes.hasFired)
    }

    /** With the right button down the left one is the trigger, and nothing below it is pressed. */
    @Test fun bothButtonsOnThePanel() {
        val player = out()
        val state = player.state
        if (!state.cockpit.areWeaponsShown) player.press(Key.F5)
        val table = Original.program["el2m03"]
        val pylon = (0..3).first { state.ship.u8(0xAC + it) != 0 }
        val at = table.u16(0x7B6 + 4 * pylon) to table.u16(0x7B8 + 4 * pylon)
        player.pass(Input(place = at)).pass(Input(buttons = 2, place = at))
        assertFalse(state.notes.hasFired)
        player.pass(Input(buttons = 3, clicks = listOf(at), place = at)).pass(Input(buttons = 3, place = at))
        assertTrue(state.notes.hasFired)
        player.go(3)
        assertEquals(0, state.cockpit.armed)
    }

    private companion object {
        const val UNDER_ATTACK = 0x98AC
        const val FIRST_FINE = 0x9E00
        const val LANDING_FINED = 0x993E
        const val POLICE = 0x0A
        const val SAVE = 0xF8
        const val NAME = 0xE0
        const val ENTER = 13
        /** A beam of 4 MW. */
        const val BEAM = 0x9A
    }
}
