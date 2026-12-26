package dev.pelotasplus.frontier

import dev.pelotasplus.frontier.data.SaveFile
import dev.pelotasplus.frontier.game.Lasting
import dev.pelotasplus.frontier.game.Pages
import dev.pelotasplus.frontier.galaxy.SpaceObject
import dev.pelotasplus.frontier.galaxy.StarNumber
import dev.pelotasplus.frontier.rules.*
import dev.pelotasplus.frontier.rules.desk.Desk
import dev.pelotasplus.frontier.rules.files.Health
import dev.pelotasplus.frontier.rules.files.SaveFolder
import dev.pelotasplus.frontier.rules.ships.Loose
import dev.pelotasplus.frontier.screens.Key
import java.io.File
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Six games played and saved here, for the original to load: tools/appsaves.py. */
class AppSavesTest {
    /** Told when a file is whole, in the middle of the pass that saves. */
    private var saved: () -> Unit = {}
    private fun lasting() = Lasting(SaveFolder { _, _ -> saved() })

    private fun Player.choose(text: Int) = press('1'.code + screen.game.rules.desk.rows.all.indexOfFirst { it.text == text }.also { check(it >= 0) { "$text is not there" } })
    private fun Player.shipyard(text: Int) = press(Key.F4).choose(Desk.SHIPYARD).choose(text)
    private fun Player.flies() = launch().go(20).press(Player.ENGINE).until("the flight") { doing == Doing.BY_HAND }

    /** To the nearest star that people live at, or to any. */
    private fun Player.jumps() = also {
        press(Key.F2)
        for (way in listOf(0xCB, 0xC8, 0xCD, 0xD0)) for (step in 1..12) {
            hold(8, way).go(2)
            if (state.panel.jumpChosen != 0 && state.goal.star != state.here.star && state.goal.needs in 1..0x7FFF && (screen.game.rules.scenery.galaxy.facts(StarNumber(state.goal.star))?.population ?: 0) > 0) {
                press(Key.F1, JUMP)
                assertEquals(Doing.JUMPING, doing)
                return@also
            }
        }
        error("no star in reach")
    }

    private fun atTheDesk() = Player(lasting = lasting()).apply {
        state.career.money = 100_000_000
        // Another ship, a part for it, goods into it.
        val old = state.ship.model
        shipyard(Desk.OTHER_SHIPS).press(FIRST_ROW)
        assertNotEquals(old, state.ship.model)
        val fitted = state.ship.fitted
        shipyard(UPGRADES)
        var n = 0
        while (state.ship.fitted == fitted) press(FIRST_ROW + n++)
        press(Key.F4).choose(Desk.STOCK_MARKET)
        repeat(3) { press(FIRST_ROW + it) }
        assertTrue(state.hold.used >= 3)
    }

    private fun afterThrowingOut() = Player(0x201, lasting()).apply {
        press(Key.F4).choose(Desk.STOCK_MARKET)
        press(FIRST_ROW, FIRST_ROW)
        val used = state.hold.used
        flies().go(40)
        while (state.status.page != CARGO) press(Key.F3)
        press(FIRST_ROW)
        assertEquals(used - 1, state.hold.used)
        assertTrue(state.things.any { it.flag != 0 && it.model == Loose.CARGO })
        go(10)
    }

    private fun inHyperspace() = Player(0x201, lasting()).flies().jumps().go(3).also { assertEquals(Doing.JUMPING, it.doing) }

    private fun Player.between(port: SpaceObject) = screen.game.rules.laws.distance(state.ship, port)

    private fun landedElsewhere() = Player(lasting = lasting()).away().jumps().alone().apply {
        until("the other system") { doing != Doing.JUMPING }
        go(30)
        val port = state.things.filter { it.flag != 0 && it.traits and Trait.STATION != 0 }.minWith(compareBy({ between(it).second }, { p -> between(p).first.maxOf { kotlin.math.abs(it) } }))
        state.world.target = port.slot
        press(Key.F1)
        repeat(3) { if (doing != Doing.AUTOPILOT) press(Player.ENGINE) }
        assertEquals(Doing.AUTOPILOT, doing)
        until("the port", 9000, 0xC5) { state.ship.space == port.slot || doing >= Doing.TO_PAD }
        press(0xC3)
        until("the berth", 9000, 0xC3) { doing == Doing.BERTHED || doing == Doing.IN_BERTH }
        go(50)
    }

    private fun withAFine() = Player(0x101, lasting()).apply {
        state.law.fine = 700
        shipyard(POLICE)
        press(Key.ESCAPE, Key.ESCAPE)
        val before = state.world.data.copyOfRange(0x4629, 0x464A)
        // The roughest detail, no dust, no sound.
        for (key in listOf(0x81, 0x85, 0x8A)) press(key)
        assertTrue((0..<0x21).count { state.world.data[0x4629 + it] != before[it] } >= 3)
        press(SAVE, NAME)
        repeat(8) { press(8) }
        type("Kate_9").press(ENTER)
    }

    /** Two hunters, one of them burst with his cargo, a missile of ours on its way to the other, the police out for our first shot. */
    private fun inAFight() = Player(0x201, lasting()).alone().flies().apply {
        val rules = screen.game.rules
        val flown = state.things.filter { it.flag != 0 }.map { it.slot }
        fun hunter(metres: Int) = checkNotNull(rules.shipyard.make(3)).also {
            val nose = state.ship.column(AHEAD)
            it.space = state.ship.space
            it.turning = state.ship.turning
            it.goal = state.world.ship
            it.owner = 0xFB
            it.order = Order.NEW_AIM
            it.putPlaces(0x2C, LongArray(3) { n -> state.ship.place[n] + metres * 1000L * nose[n] / 0x7FFF })
            it.speed = state.ship.speed
        }
        isLeftAlone = false
        fun spared() { state.ship.hull = 400 }
        hold(1, Cockpit.SPACE)
        assertEquals(6000, state.law.fine)
        until("the police", 3000) { spared(); state.law.policeOut != 0 }
        val near = hunter(900)
        val far = hunter(3000)
        state.world.target = far.slot
        state.cockpit.armed = 1
        press('m'.code)
        near.shield = 0
        near.hull = 1
        go()
        rules.damage.hurt(near, 500, state.ship.slot)
        spared()
        go(5)
        fun many(what: SpaceObject.() -> Boolean) = state.things.count { it.flag != 0 && it.slot !in flown && it.what() }
        assertTrue(many { order == Order.MISSILE } > 0 && many { order == Order.BURST } > 0 && many { model == Loose.CARGO } > 0 && many { owner == 0x0A } > 0)
        assertEquals(400, state.ship.hull)
    }

    private val games = listOf(::atTheDesk, ::afterThrowingOut, ::inHyperspace, ::landedElsewhere, ::withAFine, ::inAFight)

    /** Each can be loaded again; with FRONTIER_APPSAVES they are written there, with the memory they came from. */
    @Test fun sixGames() {
        val out = System.getenv("FRONTIER_APPSAVES")?.let(::File)
        for ((n, play) in games.withIndex()) {
            val player = play()
            if (player.state.files.mode == 0) player.press(Key.ESCAPE)
            if (player.state.files.mode == 0) player.press(Key.ESCAPE)
            var memory = ByteArray(0)
            saved = { memory = player.state.snapshot() }
            player.press(SAVE, ENTER)
            assertNull(player.screen.game.rules.filing.notice)
            val (name, data) = (player.lasting.disk as SaveFolder).files.entries.single()
            assertEquals(if (n == 4) "KATE_9._01" else "JAMESON._01", name)
            val save = assertNotNull(SaveFile.read(data))
            assertNull(Health(Original.program).trouble(save))
            val again = Player(0x401, Lasting(SaveFolder(mapOf(name to data)))).press(0x82)
            assertEquals(0, again.state.files.mode)
            again.go(20)
            if (out == null) continue
            out.mkdirs()
            File(out, "0APP${n + 1}._01").writeBytes(data)
            File(out, "state${n + 1}.bin").writeBytes(memory)
        }
    }

    /** The original has loaded them: what it held then, twenty passes of it by our rules, and its own save, which comes back to us byte for byte. */
    @Test fun whatTheOriginalMadeOfThem() {
        val cases = Reference.head("appsaves", "step4").list("cases").map { Case(it.obj) }
        val played = Reference.courses("appsaves", "step4")
        assertEquals(6, cases.size)
        val wrong = ArrayList<String>()
        for ((case, course) in cases zip played) {
            val ours = assertNotNull(SaveFile.read(case.bytes("file")), case.name)
            val again = assertNotNull(SaveFile.read(case.bytes("again")), case.name)
            assertNull(Health(Original.program).trouble(again), case.name)
            assertEquals(ours.stack.toList(), again.stack.toList(), case.name)
            val state = State.of(Original.program).apply { take(again) }
            assertTrue((0..0xFF).any { state.toSave().write(it.toByte()).contentEquals(case.bytes("again")) }, "${case.name}: another file")
            try {
                assertEquals(20, Flown(course, screens = ::Pages).fly())
            } catch (e: AssertionError) {
                wrong += e.message.orEmpty()
            }
        }
        assertEquals(emptyList(), wrong)
    }

    private companion object {
        const val FIRST_ROW = 0x80
        const val UPGRADES = 0x980D
        const val POLICE = 0x9810
        const val CARGO = 2
        const val JUMP = 0xF8
        const val SAVE = 0xF8
        const val NAME = 0xE0
        const val ENTER = 0x0D
    }
}
