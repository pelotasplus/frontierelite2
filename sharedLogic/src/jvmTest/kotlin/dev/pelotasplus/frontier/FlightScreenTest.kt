package dev.pelotasplus.frontier

import dev.pelotasplus.frontier.draw.Framebuffer
import dev.pelotasplus.frontier.draw.view.Look
import dev.pelotasplus.frontier.game.FlightScreen
import dev.pelotasplus.frontier.galaxy.SpaceObject
import dev.pelotasplus.frontier.galaxy.StarNumber
import dev.pelotasplus.frontier.numbers.s16
import dev.pelotasplus.frontier.rules.*
import dev.pelotasplus.frontier.rules.own.Middle
import dev.pelotasplus.frontier.screens.Input
import dev.pelotasplus.frontier.screens.Key
import dev.pelotasplus.frontier.screens.Next
import dev.pelotasplus.frontier.screens.OrbitMap
import dev.pelotasplus.frontier.screens.StarMap
import dev.pelotasplus.frontier.screens.screenX
import dev.pelotasplus.frontier.screens.screenY
import kotlin.math.abs
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertSame
import kotlin.test.assertTrue

/** A game with its screen, played by keys, clicks and the mouse alone. */
class FlightScreenTest {
    private class Player(how: Int = 1) {
        val screen = FlightScreen(Original.program, Recorded.scenery, how)
        val state get() = screen.game.state
        val doing get() = state.world.state
        var last: Next = Next.Stay
        val shown get() = state.panel.messageText.takeIf { state.panel.hasMessage }

        init { go() }

        fun pass(input: Input = Input()) = also { last = screen.pass(input, 2) }
        fun go(passes: Int = 1) = also { repeat(passes) { pass() } }
        fun press(vararg codes: Int) = also { for (code in codes) pass(Input(keys = listOf(code))) }
        fun click(x: Int, y: Int) = pass(Input(clicks = listOf(x to y)))
        fun hold(passes: Int, vararg scans: Int) = also { repeat(passes) { pass(Input(held = scans.toSet())) } }

        fun until(what: String, most: Int = 9000, again: Int = 0, isDone: () -> Boolean) = also {
            var n = 0
            while (!isDone()) {
                check(n++ < most) { "$what never came: state ${doing.toString(16)}, order ${state.ship.order.toString(16)}, message ${shown?.toString(16)}, height ${state.cockpit.height}" }
                if (again != 0 && state.time.pace == TimeWords.NORMAL) press(again) else go()
            }
        }

        fun view() = screen.shown.pixels.copyOfRange(0, 320 * 168)
        fun panel() = screen.shown.pixels.copyOfRange(320 * 168, 64_000)

        /** Turns the view from outside until the pointer can reach the thing, or takes it from the front; then clicks it. */
        fun clickOn(thing: SpaceObject) = also {
            for (look in listOf(Look.AHEAD, Look.REAR, Look.OUTSIDE)) {
                while (state.world.look != look) press(Key.F1)
                repeat(40) {
                    if (thing.flag and 0x28 == 8 && thing.screenX in 0..316 && thing.screenY in 6..155) {
                        // Its own mark; where another thing is as near, that one may be meant.
                        repeat(4) {
                            if (state.world.target != thing.slot) click(s16(thing.screenX), s16(thing.screenY))
                        }
                        if (state.world.target == thing.slot) return@also
                    }
                    if (look == Look.OUTSIDE) hold(3, 0xCB) else go()
                }
            }
            error("${thing.name.decodeToString()} is nowhere to be seen")
        }

        /** As if the ground were there. */
        fun crash() = screen.game.rules.damage.hurt(state.ship, 0x100_0000, state.world.ship)

        /** Out of the port and away from it. */
        fun away() = also {
            press(F4)
            go(20)
            press(ENGINE)
            until("the flight", 4000) { doing == Doing.BY_HAND || state.cockpit.height > 150_000 }
            press(WHEELS)
            // The nose up, then faster.
            hold(17, FASTER, LETTER_A)
            until("speed", 500) { hold(1, FASTER); state.cockpit.speedSet > 20_000 }
            until("height", again = 0xC2) { state.cockpit.height > 60_000_000 }
            press(0xC1)
        }
    }

    private fun things(state: State) = state.things.filter { it.flag != 0 }

    @Test fun startsFliesAndDocks() {
        val player = Player()
        val state = player.state
        assertEquals(Doing.IN_BERTH, player.doing)
        player.press(ENGINE)
        // Without leave a fine would follow; the app counts none, but one asks first.
        val other = Player()
        other.press(F4)
        assertEquals(1, other.state.cockpit.mayGo)
        assertEquals(LEAVE, other.shown)
        other.away()
        assertTrue(other.state.cockpit.speed > 0)
        // The only one there; for a ship that comes back it is a port like any other.
        val port = things(other.state).single { it.traits and 0x10 != 0 }
        assertEquals(0, other.state.world.target)
        other.clickOn(port)
        assertEquals(port.slot, other.state.world.target)
        other.press(Key.F1)
        // Off, and on again with a target: the autopilot has it.
        repeat(3) { if (other.doing != Doing.AUTOPILOT) other.press(ENGINE) }
        assertEquals(Doing.AUTOPILOT, other.doing)
        other.until("the port", 9000, 0xC4) { other.state.ship.space == port.slot || other.doing >= Doing.TO_PAD }
        other.press(0xC2)
        other.until("the berth", 9000, 0xC2) { other.doing == Doing.BERTHED || other.doing == Doing.IN_BERTH }
        assertSame(port, other.state.world.station)
        assertSame(Next.Stay, other.last)
        assertTrue(state.world.state != Doing.IN_BERTH)
    }

    @Test fun jumpsToTheNextStar() {
        val player = Player().away()
        val state = player.state
        val here = state.here.star
        val day = state.now
        player.press(0xC1, Key.F2)
        assertEquals(MapWords.STARS, state.panel.openMap)
        // The map's own way: with the arrows until the ship can reach what is chosen.
        var isFound = false
        search@ for (way in listOf(0xCB, 0xC8, 0xCD, 0xD0)) for (step in 1..12) {
            player.hold(8, way).go(2)
            isFound = state.panel.jumpChosen != 0 && state.goal.star != here && state.goal.needs in 1..0x7FFF
            if (isFound) break@search
        }
        assertTrue(isFound, "no star in reach")
        val goal = state.goal.star
        player.press(Key.F1, JUMP)
        assertEquals(Doing.JUMPING, player.doing)
        player.until("the other system", 9000) { player.doing != Doing.JUMPING }
        assertEquals(goal, state.here.star)
        assertTrue(state.now > day)
        player.go(30).press(Key.F2)
        assertEquals(goal, state.goal.star)
        assertEquals(0 to 0, state.goal.away to state.goal.needs)
    }

    @Test fun f4AsksTheRightOne() {
        val player = Player(0x201)
        val state = player.state
        assertEquals(Doing.BERTHED, player.doing)
        player.press(F4)
        assertEquals(Doing.WAY_OUT, player.doing)
        assertEquals(LEAVE, player.shown)
        player.press(F4).until("the flight") { player.doing == Doing.BY_HAND }
        player.until("silence") { player.shown == null }

        fun asks(target: Int): Int? {
            state.world.target = target
            player.press(F4)
            return player.shown.also { player.until("silence") { player.shown == null } }
        }
        val before = state.world.station
        assertEquals(null, asks(0))
        assertEquals(null, asks(things(state).first { it.traits and 0x10 == 0 && it.slot != state.world.ship }.slot))
        assertSame(before, state.world.station)
        val station = things(state).first { it.traits and 0x10 != 0 && it.traits and 0x20 == 0 }
        assertNotEquals(null, asks(station.slot))
    }

    /** The same words change by each key as in the original. Those that only drawing, the desk or the status pages use are left out. */
    @Test fun everyKeyOnEveryScreen() {
        val head = Reference.head("keytable", "step3")
        val start = head.getValue("start").obj.let { Case(it) }
        val screens = mapOf("view" to intArrayOf(), "view outside" to intArrayOf(-1), "stars" to intArrayOf(0xF2), "system" to intArrayOf(0xF2, 0xF6),
            "galaxy" to intArrayOf(0xF2, 0xFA), "orbits" to intArrayOf(0xF2, 0xF2))
        val cases = head.list("cases").map { Case(it.obj) }
        val wrong = ArrayList<String>()
        for ((name, way) in screens) {
            fun open() = Player().apply {
                val pool = start.bytes("pool")
                start.bytes("data").let { it.copyInto(state.world.data, 0, 0, minOf(it.size, state.world.data.size)) }
                Charts.load(state.things, pool, 0)
                go()
                for (step in way) {
                    if (step < 0) state.world.look = Look.OUTSIDE else state.loop.waitingKey = step
                    go(2)
                }
                go(3)
            }
            val without = open().go(2).state.world.data
            for (case in cases.filter { it.text("screen") == name }) {
                val code = case.text("code")
                if (code in LATER) continue
                val key = if (code == "any") 0x7A else code.toInt(16)
                val with = open().press(key).go().state.world.data
                val ours = OURS.filter { with[it] != without[it] }
                val ranges = case.list("changed").map { it.numbers() }
                val theirs = OURS.filter { at -> ranges.any { (from, to) -> at in from..to } }
                // What the recording tells is stretches: a byte within one may be the same.
                val missing = ranges.filter { (from, to) -> (from..to).any { it in OURS } && (from..to).none { with[it] != without[it] } }
                val more = ours - theirs.toSet()
                if (missing.isNotEmpty() || more.isNotEmpty()) {
                    wrong += "${case.name}: not ${missing.map { (a, b) -> "${a.toString(16)}-${b.toString(16)}" }}, but ${more.map { it.toString(16) }}"
                }
            }
        }
        assertEquals(emptyList(), wrong)
        assertEquals(6, screens.size)
    }

    /** Into the ground with all the engine has. */
    @Test fun aCrashEndsInTheGravestone() {
        val player = Player(0x201).press(F4)
        val state = player.state
        player.until("the flight") { player.doing == Doing.BY_HAND }
        player.press(Key.F2)
        assertFalse(state.cockpit.isOpen)
        player.crash()
        assertEquals(Doing.GONE, player.doing)
        assertTrue(state.cockpit.isOpen, "the map is still there")
        assertEquals(0, state.panel.openMap)
        player.go()
        assertTrue(player.panel().all { it.toInt() == 0 }, "the panel is still there")
        // No key helps, and none is kept for later.
        for (key in listOf(Key.F1, Key.F2, F4, Key.ESCAPE, 0xC5)) player.press(key)
        assertEquals(Look.OUTSIDE, state.world.look)
        player.until("the stone", 400) { state.world.stageLeft in 0..2 * 994 }.go(3)
        assertSame(Next.Stay, player.last)
        player.go(130)
        assertTrue(player.screen.shown.pixels.count { it.toInt() != 0 } > 2000, "no stone")
        assertSame(Next.Leave, player.pass(Input(keys = listOf('x'.code))).last)

        val patient = Player(0x201)
        patient.crash()
        var passes = 0
        while (patient.last === Next.Stay) {
            patient.go()
            assertTrue(++passes < 1000)
        }
        // 5 seconds of the wreck and 19 of the stone.
        assertTrue(passes in 24 * 25 - 5..24 * 25 + 10, "$passes")
    }

    @Test fun escStopsTheTime() {
        val player = Player(0x201).press(F4)
        val state = player.state
        player.until("the flight") { player.doing == Doing.BY_HAND }
        player.press(Key.ESCAPE).go()
        val now = state.now
        val before = player.view()
        player.go(20)
        assertEquals(now, state.now)
        player.press(Key.F1, Key.F1)
        assertEquals(Look.OUTSIDE, state.world.look)
        player.go()
        val across = state.world.outsideAcross
        player.hold(10, 0xCB)
        assertNotEquals(across, state.world.outsideAcross)
        assertFalse(before.contentEquals(player.view()))
        player.press(Key.ESCAPE).go(5)
        assertEquals(now, state.now)
        player.press(0xC1).go(5)
        assertTrue(state.now > now)
    }

    @Test fun f2WithAnArrowHeld() {
        val player = Player(0x201).press(F4)
        val state = player.state
        player.until("the flight") { player.doing == Doing.BY_HAND }
        player.hold(3, 0xCB)
        player.pass(Input(listOf(Key.F2), setOf(0xCB)))
        val x = state.maps.x
        player.hold(5, 0xCB)
        assertEquals(x - 5 * 0x800, state.maps.x)
        // The map is turned with the right button, the ship is not turned by that.
        player.pass(Input(motion = 60 to 20, buttons = 2)).go()
        assertNotEquals(listOf(0, 0), state.cockpit.pointer.toList())
        val axes = state.ship.axes.toList()
        val spin = state.ship.s16s(0x86, 3).toList()
        player.press(Key.F1).go(10)
        assertContentEquals(state.cockpit.pointerBefore, state.cockpit.pointer)
        assertEquals(axes to spin, state.ship.axes.toList() to state.ship.s16s(0x86, 3).toList())
    }

    @Test fun f1InTheClouds() {
        val player = Player(0x201).press(F4)
        val state = player.state
        player.until("the flight") { player.doing == Doing.BY_HAND }
        state.world.state = Doing.JUMPING
        state.world.stageLeft = 1_000_000
        state.time.due = Long.MAX_VALUE
        // Any pace is the clouds' own there.
        player.press(0xC1, Key.F1).go()
        assertEquals(Look.REAR, state.world.look)
        player.press(Key.F1).go()
        // There is no view to the side or from outside in them.
        assertEquals(Look.AHEAD, state.world.look)
        val left = state.world.stageLeft
        player.press(Key.F2).go(3)
        assertEquals(MapWords.STARS, state.panel.openMap)
        assertEquals(Doing.JUMPING, player.doing)
        assertTrue(state.world.stageLeft < left)
        player.press(Key.F1)
        assertTrue(state.cockpit.isOpen)
        assertEquals(Look.AHEAD, state.world.look)
    }

    /** The first picture of a map is the same each time, whatever came between. */
    @Test fun fiftyTimesEachMap() {
        val player = Player()
        val state = player.state
        // Dust drifts by even while the time stands.
        state.preferences.hasDust = false
        player.press(Key.ESCAPE).go(3)
        val ways = mapOf("stars" to listOf(Key.F2), "system" to listOf(Key.F2, 0xF6), "galaxy" to listOf(Key.F2, 0xFA), "orbits" to listOf(Key.F2, Key.F2))
        val first = HashMap<String, List<Int>>()

        // As it is seen: which entries a pass takes for its colours may differ.
        fun compare(name: String, time: Int) {
            val colours = player.screen.shown.palette.argb()
            val seen = player.screen.shown.pixels.map { colours[it.toInt() and 0xFF] }
            val same = first.getOrPut(name) { seen }
            assertEquals(emptyList(), same.indices.filter { same[it] != seen[it] }.map { Triple(it % 320, it / 320, same[it].toUInt().toString(16) + " " + seen[it].toUInt().toString(16)) }.take(12), "$name, time $time")
        }
        repeat(50) {
            for ((name, keys) in ways) {
                for (key in keys) player.press(key)
                if (name == "galaxy") player.go(3)
                compare(name, it)
                player.press(Key.F1)
                assertEquals(Middle.VIEW, state.panel.screen)
                compare("view", it)
            }
        }
        assertEquals(5, first.values.distinct().size)
    }

    /** After a jump that went wrong there may be nothing at all around us: the map of the orbits has no middle then. */
    @Test fun theOrbitsOfDeepSpace() {
        val player = Player().away()
        val state = player.state
        fun isAlone() = state.things.none { it.flag != 0 && it.mover == 1 }
        for (seed in 1..60) {
            if (isAlone()) break
            val goal = StarNumber(if (state.here.star == ROSS) SOL else ROSS)
            player.screen.game.rules.jumps.choose(checkNotNull(Recorded.scenery.galaxy.facts(goal)))
            state.panel.jumpChosen = 1
            state.goal.away = 100
            Random(seed).nextBytes(8).copyInto(state.world.data, DICE)
            state.hold.goods[Hold.HYDROGEN] = 20
            player.pass(Input(keys = listOf(JUMP), held = setOf(0x38))).until("the end of the jump") { player.doing != Doing.JUMPING }
        }
        assertTrue(isAlone(), "every jump ended beside a star")
        assertEquals(Doing.BY_HAND, player.doing)
        repeat(130) {
            // Before the first stones drift by, and with places that were never used.
            for (thing in things(state)) if (thing.slot != state.world.ship) thing.flag = 0
            for (thing in state.things) if (thing.flag == 0) {
                thing.bytes.fill(0)
                thing.put8(0x5D, thing.slot)
            }
            player.press(Key.F1, Key.F2, Key.F2)
            assertEquals(OrbitMap.MODULE, state.panel.screen)
            player.press(StarMap.NEARER, StarMap.FARTHER).click(100, 60).press(StarMap.NEARER, 0xF9, 0xF9)
        }
        // It goes down to the first thing there is, and that is our ship.
        assertEquals(state.world.ship, state.orbitMap.middle)
        // With less than that below it, it ends at 0.
        player.press(Key.F1)
        state.travel.orbitMapBody = 1
        repeat(3) { player.press(Key.F1, Key.F2, Key.F2, StarMap.NEARER) }
        assertEquals(0, state.orbitMap.middle)
    }

    // ------------------------------------------------------------- pointer

    @Test fun theMouseMovesThePointer() {
        val player = Player()
        player.pass(Input(place = 100 to 50))
        val with = player.screen.shown.pixels
        assertEquals(100 to 50, player.state.devices.x to player.state.devices.y)
        player.press(Key.ESCAPE).go()
        val here = player.screen.shown.pixels.copyOf()
        player.pass(Input(place = 200 to 90)).go()
        val there = player.screen.shown.pixels
        val changed = here.indices.filter { here[it] != there[it] }
        assertTrue(changed.isNotEmpty() && changed.all { at -> val x = at % 320; val y = at / 320; x in 100..107 && y in 50..62 || x in 200..207 && y in 90..102 }, "$changed")
        assertEquals(64_000, with.size)
    }

    /** Held, the right button turns the ship; the pointer stays. */
    @Test fun theRightButtonTurnsTheShip() {
        val player = Player(0x201).press(F4)
        val state = player.state
        player.until("the flight") { player.doing == Doing.BY_HAND }
        player.pass(Input(place = 100 to 50)).go(3)
        val axes = state.ship.axes.toList()
        repeat(10) { player.pass(Input(place = 120 + it to 60, motion = 20 to 0, buttons = 2)) }
        assertEquals(100 to 50, state.devices.x to state.devices.y)
        player.go(3)
        assertNotEquals(axes, state.ship.axes.toList())
    }

    /** While the right button steers, the left one chooses nothing, and the turn goes on. */
    @Test fun aClickWhileTheRightButtonSteers() {
        val player = Player(0x201)
        val state = player.state
        player.pass(Input(place = 0x19 to 0xC0)).go()
        val (across, _) = state.cockpit.pointer
        repeat(3) { player.pass(Input(motion = 20 to 0, buttons = 2)) }
        val step = (state.cockpit.pointer[0] - across) / 3
        assertTrue(step > 0)
        player.pass(Input(clicks = listOf(0x19 to 0xC0), motion = 20 to 0, buttons = 3))
        assertEquals(across + 4 * step, state.cockpit.pointer[0])
        assertTrue(state.devices.isRightDown && state.devices.isLeftDown)
        player.pass(Input(motion = 20 to 0, buttons = 2)).go(4)
        assertTrue(state.cockpit.isOpen, "the click came later")
    }

    /** A key held counts in the pass that hears of it. */
    @Test fun keysMoveThePointerAtOnce() {
        val player = Player()
        val devices = player.state.devices
        player.pass(Input(place = 100 to 50)).go()
        player.hold(1, 0x38, 0xCD)
        assertEquals(104 to 50, devices.x to devices.y)
        player.go()
        assertEquals(104 to 50, devices.x to devices.y)
        player.hold(1, 0x38, 0xD2)
        assertTrue(devices.isLeftDown)
    }

    @Test fun aClickOnThePanelIsItsKey() {
        val player = Player()
        val state = player.state
        for (open in listOf(Middle.MAPS, OrbitMap.MODULE)) {
            player.click(0x19, 0xC0).go()
            assertEquals(open, state.panel.screen)
        }
        player.click(5, 0xC0).go()
        assertEquals(Middle.VIEW, state.panel.screen)
        player.click(3, 0xB4).go()
        assertEquals(0, state.time.pace)
        player.click(0x18, 0xB4).go()
        assertEquals(0x26D6, state.time.pace)
    }

    /** The weapons in the middle of the panel have places of their own, and only while they are there. */
    @Test fun aClickOnAWeaponsButton() {
        val player = Player()
        val state = player.state
        player.press(0xF5).go()
        assertTrue(state.cockpit.areWeaponsShown)
        val was = state.cockpit.isTargetScanned
        val r = WEAPONS_BUTTON
        player.click(r.first, r.second).go()
        assertNotEquals(was, state.cockpit.isTargetScanned)
        player.press(0xF5).go().click(r.first, r.second).go()
        assertNotEquals(was, state.cockpit.isTargetScanned)
    }

    /** A click that was short, and two in a row, are not lost. */
    @Test fun twoClicksInTwoPasses() {
        val player = Player()
        val state = player.state
        val names = state.cockpit.areNamesShown
        player.click(0x135, 0xC0).click(0x135, 0xC0).go(3)
        assertEquals(names, state.cockpit.areNamesShown)
        player.click(0x135, 0xC0).go()
        assertEquals(!names, state.cockpit.areNamesShown)
        player.pass(Input(clicks = listOf(0x135 to 0xC0, 0x125 to 0xC0))).go(3)
        assertEquals(names, state.cockpit.areNamesShown)
    }

    @Test fun fourKeysAtOnce() {
        val player = Player()
        val state = player.state
        val names = state.cockpit.areNamesShown
        player.pass(Input(keys = listOf(Key.F1, Key.F1, NAMES, Key.F2))).go(4)
        assertEquals(Look.OUTSIDE, state.world.look)
        assertEquals(!names, state.cockpit.areNamesShown)
        assertEquals(Middle.MAPS, state.panel.screen)
    }

    @Test fun aLongPauseIsNoJump() {
        val player = Player()
        val now = player.state.now
        player.screen.pass(Input(), 30_000)
        player.go()
        assertTrue(abs(player.state.now - now) <= 3 * 1988, "${player.state.now - now}")
    }

    /** The five paces, each with its button lit until another page comes. */
    @Test fun thePaceIsSeen() {
        val player = Player()
        val seen = listOf(0xC1, 0xC2, 0xC3, 0xC4, 0xC5, Key.ESCAPE).map { key ->
            player.press(key)
            (0xB3..0xB9).flatMap { y -> player.screen.shown.pixels.copyOfRange(320 * y, 320 * y + 64).toList() }
        }
        assertEquals(6, seen.distinct().size)
        assertEquals(Framebuffer.WIDTH * Framebuffer.HEIGHT, player.screen.shown.pixels.size)
    }

    private fun assertFalse(value: Boolean, said: String? = null) = assertTrue(!value, said)

    private companion object {
        const val F4 = 0xF4
        const val ENGINE = 0xF7
        const val JUMP = 0xF8
        const val WHEELS = 0xF9
        const val NAMES = 0xFA
        const val FASTER = 0x1C
        const val LETTER_A = 0x1E
        const val LEAVE = 0x98A4
        const val DICE = 0x1FD9
        const val ROSS = 0xA925C5C1.toInt()
        const val SOL = 0xA925C600.toInt()

        /** The status pages, the desk, and what comes with weapons. */
        val LATER = setOf("f3", "f4")
        /** What the target is. */
        val WEAPONS_BUTTON = 0xB8 to 0xC0

        /** What the rules and the pages of this step keep in the data segment. */
        val OURS = listOf(0x390..0x391, 0x3AC..0x3AD, 0x3B4..0x3B5, 0x3C4..0x3C5, 0x1FC1..0x1FC2, 0x2075..0x2077, 0x2079..0x2079, 0x209F..0x20A6, 0x213F..0x2141, 0x2145..0x2145,
            0x2147..0x2152, 0x215B..0x215C, 0x2176..0x2176, 0x2197..0x219A, 0x2203..0x2208, 0x4623..0x4628, 0x4B0F..0x4B10, 0x4B35..0x4B35, 0x5709..0x570E)
            .flatten()
    }

    // --------------------------------------------------------- second keys

    /** Brackets go through the paces, 5 stands for F5: what a browser or the machine may keep for itself. */
    @Test fun secondKeys() {
        val player = Player(0x201)
        val time = player.state.time
        val paces = ArrayList<Int>()
        repeat(5) { player.press(']'.code); paces += time.pace }
        assertEquals(listOf(0x26D6, 0x1845C, 0xF2B98, 0x97B3F0, 0x97B3F0), paces)
        paces.clear()
        repeat(5) { player.press('['.code); paces += time.pace }
        assertEquals(listOf(0xF2B98, 0x1845C, 0x26D6, TimeWords.NORMAL, TimeWords.NORMAL), paces)
        // After a pause the time goes on as it is chosen: at its normal pace.
        player.press(Key.ESCAPE, '['.code)
        assertEquals(0, time.pace)
        player.press(']'.code)
        assertEquals(TimeWords.NORMAL, time.pace)

        fun words(key: Int) = Player().press(Key.F2).hold(8, 0xCB).press(key).go(5).state.data.bytes.toList()
        assertNotEquals(words('6'.code), words(Key.F5))
        assertEquals(words(Key.F5), words('5'.code))
    }
}
