package dev.pelotasplus.frontier

import dev.pelotasplus.frontier.data.Fields
import dev.pelotasplus.frontier.draw.Framebuffer
import dev.pelotasplus.frontier.draw.Palettes
import dev.pelotasplus.frontier.draw.view.World
import dev.pelotasplus.frontier.game.Rules
import dev.pelotasplus.frontier.galaxy.FrameLeftovers
import dev.pelotasplus.frontier.galaxy.Leftovers
import dev.pelotasplus.frontier.galaxy.SpaceObject
import dev.pelotasplus.frontier.rules.MapWords
import dev.pelotasplus.frontier.rules.Said
import dev.pelotasplus.frontier.rules.State
import dev.pelotasplus.frontier.rules.goalInTheEnd
import dev.pelotasplus.frontier.rules.order
import dev.pelotasplus.frontier.rules.own.Middle
import dev.pelotasplus.frontier.screens.*
import dev.pelotasplus.frontier.texts.Argument
import dev.pelotasplus.frontier.texts.Values
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** All maps over the state of a recording. */
class Charts(val state: State, spare: ByteArray) {
    private val data = Fields(state.world.data)
    val instruments = Instruments(state)
    val rules = Rules(state, Recorded.scenery)
    private val turner = PageTurner(state)
    val side = MapSide(state, Recorded.scenery, instruments.write, instruments.panel, rules.middle, rules.jumps, turner) { rules.messages.message?.let(::whole) }
    val orbits = OrbitMap(side, rules.orbits)
    val pages = SystemPages2D(side, orbits)
    val map = StarMap(side, GalaxyMap(side), pages, orbits)

    init {
        spare.copyInto(pages.list, 0, 4, 4 + pages.list.size)
        load(orbits.things, spare, 4)
        for (n in 0..1) side.canvas.edges[n] = (0..3).fold(0) { sum, k -> sum or (state.world.data[0x57C7 + 4 * n + k].toInt() and 0xFF shl 8 * k) }
    }

    /** A message as it lies in the memory, with its values. */
    private fun whole(said: Said): Said {
        val values by data.array(0x4B13, 6)
        fun long(n: Int) = (values[2 * n] and 0xFFFF) or (values[2 * n + 1] shl 16)
        val kind by data.s16(0x4B1F)
        return Said(said.text, false, Values(long(0), long(1), long(2), e = Argument(0)), if (kind < 0) null else state.ship.name, kind = kind)
    }

    companion object {
        fun load(things: Array<SpaceObject>, pool: ByteArray, start: Int) {
            for (thing in things) thing.flag = pool[start + thing.slot].toInt() and 0xFF
            var at = start + 0x74
            for (thing in things) {
                val size = if (thing.slot == 0) 0x60 else SpaceObject.SIZE
                pool.copyInto(thing.bytes, 0, at, at + size)
                at += size
            }
        }
    }
}

class MapsTest {
    private fun wrong(case: Case, ours: Charts, page: Page, on: Framebuffer): String? {
        difference(case.bytes("pixels"), on.pixels)?.let { return it }
        val theirs = case.bytes("palette")
        val fixed = Palettes(Original.program).fixed
        val made = ours.state.world.colours.palette(fixed).rgb
        page.colours?.copyInto(made, 384)
        val seen = on.pixels.map { it.toInt() and 0xFF }.toSet()
        return seen.firstOrNull { n -> (0..2).any { made[3 * n + it] != theirs[3 * n + it] } }?.let { "colour ${it.toString(16)}" }
    }

    private fun check(set: String, size: Int, one: (Case) -> String?) {
        val cases = Reference.stream(set, "step3").toList()
        val wrong = cases.mapNotNull { case ->
            val said = try { one(case) } catch (e: Exception) { e.stackTraceToString().lines().take(6).joinToString(" ") }
            said?.let { "${case.name}: $it" }
        }
        assertTrue(wrong.isEmpty(), "$set: ${wrong.size} of ${cases.size} differ\n" + wrong.take(8).joinToString("\n"))
        assertEquals(size, cases.size)
    }

    private fun charts(case: Case) = Charts(Instruments.of(case).state, case.bytes("spare"))

    /** One picture of whichever map is open. What only the way there tells stands in `at`. */
    private fun page(case: Case): String? {
        val ours = charts(case)
        val state = ours.state
        val at = case.text("at")
        val on = Framebuffer()
        val isOfOrbits = state.orbitMap.open != 0
        val page: Page = if (isOfOrbits) ours.orbits else ours.map
        var frames = emptyList<FrameLeftovers>().iterator()
        if (isOfOrbits) {
            frames = case.cases("frames").map(Passes::frame).iterator()
            ours.orbits.isFresh = at == "opened"
        } else when (state.panel.openMap) {
            MapWords.STARS -> {
                if (at == "again") {
                    ours.pages.show(SystemPages2D.OVERVIEW)
                    ours.map.isBack = true
                }
                // The picture was taken before this pass took its key.
                ours.map.key(state.loop.waitingKey)
            }
            MapWords.SYSTEM -> when (at) {
                "system" -> ours.pages.show(SystemPages2D.OVERVIEW)
                "goods" -> ours.pages.show(SystemPages2D.GOODS)
                "government" -> ours.pages.show(SystemPages2D.GOVERNMENT)
                "unexplored again" -> {
                    ours.pages.show(SystemPages2D.GOODS)
                    ours.pages.show(SystemPages2D.OVERVIEW)
                }
                else -> ours.pages.show(at.toInt())
            }
        }
        page.draw(on, Leftovers(frames = frames))
        wrong(case, ours, page, on)?.let { return it }
        if (frames.hasNext()) return "not every frame was made"
        val areas = page.areas().map { listOf(it.left, it.top, it.right, it.bottom, it.code) }
        val theirs = case.list("areas").map { it.numbers().toList() }
        return if (areas == theirs) null else "places to click: $areas, not $theirs"
    }

    @Test fun everyStarMap() = check("starmap", 110, ::page)
    @Test fun everyGalaxyMap() = check("galaxymap", 62, ::page)
    @Test fun everySystemPage() = check("systemmap", 237, ::page)
    @Test fun everyOrbitMap() = check("orbits", 47, ::page)
    @Test fun everyMapOfAFlight() = check("orbits-live", 30, ::page)

    @Test fun everyViewOfOrbits() = check("orbits-views", 20) { case ->
        val ours = charts(case)
        val on = Framebuffer(case.bytes("back"))
        val frames = case.cases("frames").map(Passes::frame).iterator()
        ours.instruments.panel.pass(on)
        ours.orbits.view(on, Leftovers(frames = frames))
        wrong(case, ours, ours.orbits, on) ?: if (frames.hasNext()) "not every frame was made" else null
    }

    /** One pass of a map with a key changes the same memory. */
    @Test fun everyMapKey() {
        val head = Reference.head("mapkeys", "step3")
        val bases = head.list("bases").map { unpack(it.text) }
        val compared = head.list("compared").map { it.numbers() }
        val wrong = ArrayList<String>()
        val cases = head.list("cases").map { Case(it.obj) }
        for (case in cases) {
            val memory = bases[case.int("base")].copyOf()
            for (piece in case.list("before")) {
                val (at, bytes) = piece.list
                bytes.bytes.copyInto(memory, at.int)
            }
            val said = try { playedKey(case, memory, compared) } catch (e: Exception) { e.stackTraceToString().lines().take(6).joinToString(" ") }
            if (said != null) wrong += "${case.name}: $said"
        }
        assertTrue(wrong.isEmpty(), "${wrong.size} of ${cases.size} differ\n" + wrong.take(8).joinToString("\n"))
        assertEquals(4800, cases.size)
    }

    private fun playedKey(case: Case, memory: ByteArray, compared: List<IntArray>): String? {
        val state = State.of(Original.program)
        memory.copyInto(state.world.data, 0, 0, DATA_END)
        Charts.load(state.things, memory, DATA_END)
        val ours = Charts(state, memory.copyOfRange(DATA_END + POOL_SIZE, memory.size))
        val key = state.loop.waitingKey
        fun given(page: Page) {
            state.loop.waitingKey = 0
            if (!page.key(key)) state.loop.waitingKey = key
        }
        when (case.text("at")) {
            "el2m02:2758" -> ours.map.open()
            "el2m02:29ca" -> given(ours.map)
            else -> {
                given(ours.orbits)
                ours.rules.messages.put()
            }
        }
        val after = case.bytes("after")
        var n = 0
        for ((from, to) in compared) for (at in from..<to) {
            if (state.world.data[at] != after[n]) return "key ${key.toString(16)}: DS:${at.toString(16)} is ${state.world.data[at].toUByte().toString(16)}, not ${after[n].toUByte().toString(16)}"
            n++
        }
        val goal = listOf(state.ship.order, state.ship.goalInTheEnd)
        val theirs = listOf(after[n].toInt() and 0xFF, after[n + 1].toInt() and 0xFF)
        return if (goal == theirs) null else "the ship goes to $goal, not $theirs"
    }

    /** What nobody recorded: with the time looked at, all bodies move, and back to where they were. */
    @Test fun timeOnTheMapOfTheOrbits() {
        val game = dev.pelotasplus.frontier.game.Game(Original.program, Recorded.scenery, 1, isPeaceful = true)
        val ours = Charts(game.state, ByteArray(0x8100))
        ours.map.open()
        ours.map.open()
        val state = ours.state
        fun places() = ours.orbits.things.filter { it.flag != 0 && it.data.u8(0x5E) == 1 && it.parent != 0 && it.data.u8(0x118) and 0x20 == 0 }.map { listOf(it.x, it.y, it.z) }
        val before = places()
        val here = state.things.map { it.bytes.copyOf() }
        assertTrue(before.size >= 2, "${before.size} bodies")
        val time = state.orbitMap.time
        state.devices.x = 0x106 + 0x3A
        state.devices.y = 0xB6
        assertTrue(ours.orbits.key(0x80))
        // 29 squared, in quarters of 1/4096 of a day.
        assertEquals(841L shl 18, state.orbitMap.time - time)
        assertTrue(places().zip(before).all { (a, b) -> a != b })
        state.devices.x = 0x106
        assertTrue(ours.orbits.key(0x80))
        // The original puts the upper half of the number in once more, so the way back is a little shorter.
        assertEquals(time + 4 * 0xFFFF, state.orbitMap.time)
        val gaps = places().zip(before).flatMap { (a, b) -> a.zip(b) { p, q -> kotlin.math.abs(p - q) } }
        // These are five seconds, 150 km for a planet as fast as the Earth.
        assertTrue(gaps.max() < 1L shl 28, "${gaps.max()} mm off")
        state.things.forEachIndexed { n, thing -> assertContentEquals(here[n], thing.bytes, "thing $n of the game") }
    }

    /** A star on whose system the original stops for good shows its page here. */
    @Test fun aStarThatHangs() {
        val game = dev.pelotasplus.frontier.game.Game(Original.program, Recorded.scenery, 1, isPeaceful = true)
        val ours = Charts(game.state, ByteArray(0x8100))
        val number = dev.pelotasplus.frontier.galaxy.StarNumber(Reference.cases("endless").first().bits("number"))
        ours.map.open()
        val facts = checkNotNull(Recorded.scenery.galaxy.facts(number))
        ours.rules.jumps.choose(facts)
        ours.state.goal.population = 1
        ours.state.panel.jumpChosen = 0x80
        ours.state.panel.toChoose = 0
        assertTrue(ours.map.key(0xF6))
        val on = Framebuffer()
        ours.map.draw(on, Leftovers.NONE)
        assertTrue(ours.map.areas().any { it.code == 0x80 }, "the star is not there")
    }

    @Test fun theMiddleOfThePanelGoesFromHandToHand() {
        val game = dev.pelotasplus.frontier.game.Game(Original.program, Recorded.scenery, 1, isPeaceful = true)
        val ours = Charts(game.state, ByteArray(0x8100))
        ours.map.open()
        ours.map.key(0)
        assertEquals(Middle.MAPS, ours.state.panel.owner)
        ours.map.close()
        assertEquals(0, ours.state.panel.openMap)
        assertTrue(ours.state.panel.owner != Middle.MAPS)
    }

    private companion object {
        const val DATA_END = 0x8F40
        const val POOL_SIZE = 0x74 + 0x60 + 114 * SpaceObject.SIZE
    }
}
