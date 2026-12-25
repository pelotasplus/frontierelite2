package dev.pelotasplus.frontier

import dev.pelotasplus.frontier.game.Game
import dev.pelotasplus.frontier.game.Rules
import dev.pelotasplus.frontier.galaxy.Facts
import dev.pelotasplus.frontier.galaxy.Place
import dev.pelotasplus.frontier.galaxy.Square
import dev.pelotasplus.frontier.galaxy.StarNumber
import dev.pelotasplus.frontier.rules.*
import dev.pelotasplus.frontier.screens.Input
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.seconds
import kotlin.time.measureTime

/** Long, fast and wild games: nothing throws, hangs, fills up or slows down. */
class EnduranceTest {
    private fun game(start: Int, draws: Boolean = false) =
        if (draws) Game(Original.program, Recorded.scenery, start, isPeaceful = true) else Game(Original.program, Recorded.scenery, start, isPeaceful = true) { NoScreens }

    private fun Game.passes(many: Int, input: (Int) -> Input = { Input() }) = repeat(many) { pass(input(it), 2) }
    private val Game.used get() = state.things.count { it.flag != 0 }

    /** The state in which the journey is after so many passes. */
    private fun after(name: String, passes: Int): Pair<String, Game> {
        val journey = Journey(Reference.head("journeys", "step3").list("cases").map { Case(it.obj) }.first { it.name == name })
        repeat(passes) { journey.pass(it) }
        return "$name after $passes" to journey.game
    }

    private fun Game.above(metres: Long) = also {
        val ship = state.ship
        // Straight up from the port by so many metres of the way from the middle.
        val radius = kotlin.math.sqrt(ship.place.sumOf { it.toDouble() * it })
        ship.putPlaces(0x2C, LongArray(3) { ship.place[it] + (ship.place[it] / radius * metres * 1000).toLong() })
        ship.order = 0
        state.world.state = Doing.BY_HAND
    }

    @Test fun fastestTimeAnywhere() {
        val stops = listOf(
            "on the ground" to game(2),
            "in the hall" to game(3),
            "a kilometre over Mars" to game(2).above(1000),
            "one pass before midnight" to game(3).also { it.state.world.clock = -1 },
            after("neighbour", 1108),
            after("port", 900),
            after("neighbour", 1400),
            after("landing", 1400),
            after("week", 700),
            after("far", 1000),
        )
        assertEquals(Doing.JUMPING, stops[4].second.state.world.state)
        val slowest = stops.map { (name, game) ->
            var most = 0.seconds
            repeat(3000) {
                val took = measureTime { game.pass(Input(keys = if (it % 25 == 0) listOf(FASTEST) else emptyList()), 2) }
                if (took > most) most = took
            }
            name to most
        }
        assertTrue(slowest.all { it.second < 1.seconds }, "$slowest")
    }

    @Test fun fiftyJumps() {
        val game = game(1)
        val state = game.state
        val rules = game.rules
        game.above(0)
        val dice = Random(4)
        var jumps = 0
        while (jumps < 50) {
            state.ship.tank = 1
            state.hold.room = 100
            state.hold.goods[Hold.HYDROGEN] = 100
            state.hold.used = 100
            // The ship is wherever the last jump ended, far from everything.
            val here = nextTo(rules, dice)
            rules.jumps.choose(here)
            state.panel.jumpChosen = 1
            state.cockpit.height = -1
            state.world.state = Doing.BY_HAND
            game.pass(Input(keys = listOf(JUMP)), 2)
            assertEquals(Doing.JUMPING, state.world.state, "jump $jumps to ${here.name.decodeToString()}")
            var n = 0
            while (state.world.state == Doing.JUMPING) {
                game.pass(Input(), 2)
                check(n++ < 5000) { "The clouds never end" }
            }
            jumps++
            assertTrue(game.used <= 114, "after jump $jumps: ${game.used}")
            val strangers = state.things.filter { it.flag != 0 && it.slot != state.world.ship && it.mover != BODY && it.mover != ANOTHERS && it.mover != 0 }
            assertEquals(emptyList(), strangers.map { "${it.slot}: ${it.mover}" })
            assertEquals(1, state.things.count { it.flag != 0 && it.mover == 3 }, "after jump $jumps")
        }
    }

    @Test fun anHourOfFlight() {
        val game = game(2).above(100_000)
        fun memory(): Long {
            repeat(3) { System.gc() }
            return Runtime.getRuntime().let { it.totalMemory() - it.freeMemory() }
        }
        game.passes(1000)
        val used = game.used
        // The best of ten: other work on the machine makes a single one slow.
        fun fastest() = (1..10).minOf { measureTime { game.passes(1000) } }
        val first = fastest()
        val before = memory()
        game.passes(69_000)
        val more = memory() - before
        val last = fastest()
        assertEquals(Doing.BY_HAND, game.state.world.state)
        assertEquals("Mars", game.state.things[game.state.ship.space].name.decodeToString())
        assertTrue(game.used <= used + 25, "$used things, then ${game.used}")
        assertTrue(last < first * 2, "$first, then $last")
        assertTrue(more < 5_000_000, "$more bytes more")
    }

    @Test fun keysByChance() {
        val codes = (1..0xFF).toList()
        for (seed in 1..20) {
            val dice = Random(seed)
            val game = game(seed % 3 + 1, draws = seed % 4 == 0)
            var last = ""
            try {
                repeat(2000) {
                    val keys = if (dice.nextInt(4) == 0) listOf(if (dice.nextInt(3) == 0) 0xC1 + dice.nextInt(5) else codes.random(dice)) else emptyList()
                    last = "pass $it, state ${game.state.world.state.toString(16)}, keys $keys"
                    if (dice.nextInt(20) == 0) game.state.world.data[0x8708 + dice.nextInt(0x100)] = if (dice.nextBoolean()) 0 else 0x80.toByte()
                    if (dice.nextInt(200) == 0) game.rules.orders.mayStart()
                    if (dice.nextInt(100) == 0) game.state.world.target = game.state.things.filter { t -> t.flag != 0 }.random(dice).slot
                    game.pass(Input(keys = keys), 1 + dice.nextInt(4))
                }
            } catch (e: Throwable) {
                throw AssertionError("game $seed, $last", e)
            }
        }
    }

    /** Another star that the ship can reach, taken by chance. */
    private fun nextTo(rules: Rules, dice: Random): Facts {
        val state = rules.state
        val galaxy = rules.scenery.galaxy
        val at = StarNumber(state.here.star).square
        val here = with(state.here) { Place(x, y, z) }
        val stars = (-1..1).flatMap { x -> (-1..1).map { y -> Square(at.x + x, at.y + y) } }
            .flatMap { square -> List(galaxy.count(square)) { galaxy.facts(StarNumber(square, it)) } }.filterNotNull()
        return stars.filter { rules.reach.measure(state.ship, galaxy.distance(it.place, here)).isPossible && it.number.bits != state.here.star }.random(dice)
    }

    private companion object {
        const val FASTEST = 0xC5
        const val JUMP = 0xF8
        const val BODY = 1
    }
}
