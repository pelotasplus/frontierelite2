package dev.pelotasplus.frontier

import dev.pelotasplus.frontier.game.Game
import dev.pelotasplus.frontier.game.Rules
import dev.pelotasplus.frontier.galaxy.Facts
import dev.pelotasplus.frontier.galaxy.Place
import dev.pelotasplus.frontier.galaxy.SpaceObject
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
        if (draws) Game(Original.program, Recorded.scenery, start) else Game(Original.program, Recorded.scenery, start) { NoScreens }

    private fun Game.passes(many: Int, input: (Int) -> Input = { Input() }) = repeat(many) { pass(input(it), 2) }
    private val Game.used get() = state.things.count { it.flag != 0 }

    private val journeys = Reference.head("journeys", "step5").list("cases").map { Case(it.obj) }

    /** The journey as far as [what] is so for the first time; it is told the star at which the journey began. */
    private fun during(name: String, what: String, isThere: State.(Int) -> Boolean): Pair<String, Game> {
        val journey = Journey(journeys.first { it.name == name })
        val from = journey.game.state.here.star
        var n = 0
        while (!journey.game.state.isThere(from)) {
            check(n < journey.passes) { "$name: never $what" }
            journey.pass(n++)
        }
        return "$name, $what" to journey.game
    }

    /** Whoever hunts us may hit: this ship lasts for ever. */
    private fun Game.spared() = also { if (state.world.state != Doing.GONE) state.ship.hull = 30_000 }
    private val State.hunters get() = things.filter { it.flag != 0 && it.mover == ANOTHERS && it.goal == world.ship && it.order < Order.MISSILE }

    private fun Game.above(metres: Long) = also {
        val ship = state.ship
        // Straight up from the port by so many metres of the way from the middle.
        val radius = kotlin.math.sqrt(ship.place.sumOf { it.toDouble() * it })
        ship.putPlaces(0x2C, LongArray(3) { ship.place[it] + (ship.place[it] / radius * metres * 1000).toLong() })
        ship.order = 0
        state.world.state = Doing.BY_HAND
    }

    @Test fun fastestTimeAnywhere() {
        var top = 0
        val stops = listOf(
            "on the ground" to game(2),
            "in the hall" to game(3),
            "a kilometre over Mars" to game(2).above(1000),
            "one pass before midnight" to game(3).also { it.state.world.clock = -1 },
            during("neighbour", "in the clouds") { world.state == Doing.JUMPING },
            during("port", "under the autopilot") { world.state == Doing.AUTOPILOT },
            during("neighbour", "in the new system") { world.state != Doing.JUMPING && here.star != it },
            during("landing", "near the ground") { top = maxOf(top, cockpit.height); top > 200_000 && cockpit.height in 1..top / 4 },
            during("week", "hunted") { hunters.isNotEmpty() },
            during("hunted", "in a fight") { hunters.any { it.farness < 8 } },
            during("far", "far away") { world.state != Doing.JUMPING && here.star != it },
        )
        val slowest = stops.map { (name, game) ->
            var most = 0.seconds
            repeat(3000) {
                game.spared()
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
                game.spared().pass(Input(), 2)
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
                    // Every other ship is lost sooner or later.
                    if (seed % 2 == 0) game.spared()
                    game.pass(Input(keys = keys, held = if (dice.nextInt(3) == 0) setOf(Cockpit.SPACE) else emptySet()), 1 + dice.nextInt(4))
                }
            } catch (e: Throwable) {
                throw AssertionError("game $seed, $last", e)
            }
        }
    }

    /** Many ships, each with any gun and any missiles, among them and after us; the list of things full to its last place. */
    @Test fun aHundredFights() {
        var most = 0
        var lost = 0
        for (seed in 1..100) {
            val dice = Random(seed)
            val game = game(2).above(100_000)
            val state = game.state
            var last = ""
            try {
                game.passes(5)
                val ships = List(3 + dice.nextInt(6)) { checkNotNull(game.rules.shipyard.make(dice.nextInt(11))) }
                for (ship in ships) arm(state, ship, if (dice.nextInt(3) == 0) ships.random(dice).slot else state.world.ship, dice)
                with(state.ship) {
                    fitted = fitted or (1 shl 0x15) or (1 shl 0x1A) or (if (dice.nextBoolean()) 1 shl 0x1B else 0)
                    for (n in 0..3) put8(0xAC + n, 0x80 + 1 + dice.nextInt(5))
                    put8(0xA8, dice.nextInt(1, 10) shl 3)
                }
                // Stones, for whatever has no room.
                if (seed % 2 == 0) while (state.things.any { it.slot > 0 && it.flag == 0 }) state.add(0x4B, ships[0], 0x4C)?.also { it.order = Order.STONE }
                repeat(600) {
                    last = "pass $it"
                    if (seed % 3 != 0) game.spared()
                    if (dice.nextInt(50) == 0) state.hunters.randomOrNull(dice)?.let { h -> state.world.target = h.slot }
                    val keys = if (dice.nextInt(40) == 0) listOf("meb".random(dice).code) else emptyList()
                    if (keys.isNotEmpty()) state.cockpit.armed = 1 + dice.nextInt(4)
                    game.pass(Input(keys = keys, held = if (dice.nextInt(4) != 0) setOf(Cockpit.SPACE) else emptySet()), 1 + dice.nextInt(4))
                    most = maxOf(most, game.used)
                }
                if (state.world.state == Doing.GONE) lost++
                last = "afterwards"
                // Whoever comes later, the police too, would begin anew; and a missile may follow us for minutes.
                repeat(500) {
                    for (thing in state.things) if (thing.flag != 0 && thing.mover == ANOTHERS && thing.order <= Order.MINE) state.remove(thing)
                    game.spared().pass(Input(), 2)
                }
            } catch (e: Throwable) {
                throw AssertionError("fight $seed, $last", e)
            }
            assertEquals(state.things.count { it.slot > 0 && it.flag and State.PASSING != 0 }, state.time.passing, "fight $seed")
            // Once the ship is lost all stands still.
            if (game.isOver) continue
            val left = state.things.filter { it.flag != 0 && it.mover == ANOTHERS && it.order in listOf(Order.BURST, Order.SMOKE) }
            assertEquals(emptyList(), left.map { "${it.slot}: order ${it.order.toString(16)} model ${it.model.toString(16)}" }, "fight $seed")
        }
        assertTrue(most >= 114, "the list was never full: $most")
        assertTrue(lost > 10, "only $lost were lost")
    }

    private fun arm(state: State, ship: SpaceObject, goal: Int, dice: Random) {
        ship.space = state.ship.space
        ship.turning = state.ship.turning
        ship.goal = goal
        ship.goalInTheEnd = goal
        ship.owner = 0xFB
        ship.order = Order.NEW_AIM
        ship.putPlaces(0x2C, LongArray(3) { state.ship.place[it] + dice.nextLong(-4_000_000, 4_000_000) })
        ship.speed = state.ship.speed
        ship.put8(0xA8, dice.nextInt(1, 10) shl 3)
        for (n in 0..7) ship.put8(0xAC + n, if (dice.nextBoolean()) 0x80 + 1 + dice.nextInt(5) else 0)
        ship.fitted = ship.fitted or dice.nextInt()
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
