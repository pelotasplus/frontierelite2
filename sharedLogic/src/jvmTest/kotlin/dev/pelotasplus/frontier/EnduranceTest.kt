package dev.pelotasplus.frontier

import dev.pelotasplus.frontier.game.Game
import dev.pelotasplus.frontier.game.Rules
import dev.pelotasplus.frontier.galaxy.Facts
import dev.pelotasplus.frontier.galaxy.Place
import dev.pelotasplus.frontier.galaxy.SpaceObject
import dev.pelotasplus.frontier.galaxy.Square
import dev.pelotasplus.frontier.galaxy.StarNumber
import dev.pelotasplus.frontier.rules.*
import dev.pelotasplus.frontier.rules.desk.Desk
import dev.pelotasplus.frontier.rules.desk.StatusBook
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
                    val keys = if (dice.nextInt(4) == 0) listOf(when (dice.nextInt(9)) { in 0..2 -> 0xC1 + dice.nextInt(5); 3 -> 'd'.code; 4 -> 0xF3; 5 -> 0x80 + dice.nextInt(20); else -> codes.random(dice) }) else emptyList()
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

    /** Every kind of agreement, made and kept by chance; the list of things full to its last place in every tenth. */
    @Test fun aHundredCareers() {
        val done = sortedMapOf<String, Int>()
        for (seed in 1..100) {
            val dice = Random(seed)
            val game = if (seed % 25 == 0) game(1 + seed % 3, draws = true) else Game(Original.program, Recorded.scenery, 1 + seed % 3, screens = ::KeysOnly)
            val state = game.state
            val rules = game.rules
            val cabins = 1 + dice.nextInt(9)
            var last = ""
            fun met(what: String, isSo: Boolean) { if (isSo) done[what] = (done[what] ?: 0) + 1 }
            fun input(key: Int = 0) {
                last = "$last ${key.toString(16)}".takeLast(200)
                val before = listOf(state.status.clients, state.cockpit.hands, state.contracts.count, rules.machines.count)
                game.spared().pass(Input(keys = if (key != 0) listOf(key) else emptyList()), 1 + dice.nextInt(4))
                val now = listOf(state.status.clients, state.cockpit.hands, state.contracts.count, rules.machines.count)
                for ((n, what) in listOf("client", "hand", "contract", "machine").withIndex()) {
                    met("$what comes", now[n] > before[n])
                    met("$what goes", now[n] < before[n])
                }
                assertTrue(now[0] in 0..59 && now[1] in 0..20 && now[2] in 0..6 && now[3] in 0..10, "$now")
                assertTrue(state.notes.machinesAboard in 0..now[3], "${state.notes.machinesAboard} of ${now[3]} machines")
            }
            try {
                state.career.money = 50_000_000
                state.career.score = 0x20000
                state.career.forFederation = 0x5000
                state.career.reputation = 3
                state.hold.freeCabins = cabins
                state.hold.room = 400
                state.cockpit.handsWanted = 1 + dice.nextInt(20)
                repeat(30) {
                    if (state.world.state == Doing.GONE || game.isOver) return@repeat
                    // Prison is another test's.
                    state.law.fine = 0
                    state.career.money = 50_000_000
                    if (seed % 10 == 0) while (state.things.any { it.slot > 0 && it.flag == 0 }) state.add(0x4B, state.things[90], 0x4C)?.also { it.order = Order.STONE }
                    val isInPort = state.world.state == Doing.BERTHED || state.world.state == Doing.IN_BERTH
                    when (if (isInPort) dice.nextInt(10) else 6 + dice.nextInt(4)) {
                        in 0..5 -> {
                            // The board, and then whatever row there is.
                            input(0xF4)
                            input('1'.code + rules.desk.rows.all.indexOfFirst { it.text == Desk.BOARD })
                            repeat(25) { input(if (dice.nextInt(6) == 0) listOf(3, 5, 6).random(dice) else 0x80 + dice.nextInt(14)) }
                            input(0xF1)
                        }
                        6 -> {
                            val was = state.world.state
                            if (rules.machines.count < 10) {
                                rules.machines.buy()
                                met("machine comes", true)
                            }
                            // One in two is lost where it stands.
                            if (dice.nextBoolean()) state.things.firstOrNull { it.flag != 0 && it.model == 0x78 }?.let {
                                val many = rules.machines.count
                                rules.endings.vanish(it)
                                met("machine goes", rules.machines.count < many)
                            }
                            state.world.state = Doing.LANDED
                            repeat(4) {
                                input('d'.code)
                                repeat(5) { input() }
                            }
                            if (state.world.state == Doing.LANDED) state.world.state = was
                        }
                        7 -> {
                            input(0xF1)
                            state.status.next = if (dice.nextBoolean()) StatusBook.THE_CREW else 2 * dice.nextInt(7)
                            input(0xF3)
                            repeat(6) { input(0x80 + dice.nextInt(4)) }
                        }
                        8 -> {
                            // Two weeks.
                            val day = state.world.day
                            var n = 0
                            while (state.world.day < day + 14 && n++ < 600 && !game.isOver) input(if (state.time.pace == TimeWords.NORMAL) FASTEST else 0)
                        }
                        else -> if (!game.isOver) {
                            state.ship.drive = maxOf(state.ship.drive, 6)
                            state.hold.goods[Hold.HYDROGEN] = 100
                            state.hold.used = (0..<state.hold.goods.size).sumOf { state.hold.goods[it] }
                            state.goal.away = 0
                            // Some of what is to be done is done.
                            if (state.contracts.count > 0 && dice.nextBoolean()) state.contracts.end(0, 0xFF)
                            // Where somebody wants to go, or wants something done; or home.
                            val stars = List(state.status.clients) { state.status.client(it).i32(4) } + List(state.contracts.count) { state.contracts[it].i32(if (dice.nextBoolean()) 2 else 0x26) }
                            ((if (state.contracts.count > 0 && state.contracts[0].u8(1) != 0) state.contracts[0].i32(0x26) else stars.randomOrNull(dice))?.let { rules.scenery.galaxy.facts(StarNumber(it)) } ?: anyNextTo(rules, dice))?.let { there ->
                                rules.jumps.choose(there)
                                state.panel.jumpChosen = 1
                                state.cockpit.height = -1
                                state.world.state = Doing.BY_HAND
                                state.goal.away = 1
                                input(JUMP)
                                var n = 0
                                while (state.world.state == Doing.JUMPING && n++ < 3000) input()
                            }
                            // Straight into a port, if there is one.
                            state.ports.all.firstOrNull()?.takeIf { state.world.state == Doing.BY_HAND }?.let { port ->
                                rules.ourShip.isAt(state.things[port.slot])
                                state.world.state = Doing.IN_BERTH
                                rules.events.send(5, state.ship)
                            }
                            repeat(150) { input() }
                        }
                    }
                }
            } catch (e: Throwable) {
                throw AssertionError("career $seed, keys $last", e)
            }
        }
        val all = listOf("client", "hand", "contract", "machine").flatMap { listOf("$it comes", "$it goes") }
        assertEquals(emptyList(), all.filter { (done[it] ?: 0) < 10 }, "$done")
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
    private fun nextTo(rules: Rules, dice: Random): Facts = checkNotNull(anyNextTo(rules, dice))

    private fun anyNextTo(rules: Rules, dice: Random): Facts? {
        val state = rules.state
        val galaxy = rules.scenery.galaxy
        val at = StarNumber(state.here.star).square
        val here = with(state.here) { Place(x, y, z) }
        val stars = (-1..1).flatMap { x -> (-1..1).map { y -> Square(at.x + x, at.y + y) } }
            .flatMap { square -> List(galaxy.count(square)) { galaxy.facts(StarNumber(square, it)) } }.filterNotNull()
        return stars.filter { rules.reach.measure(state.ship, galaxy.distance(it.place, here)).isPossible && it.number.bits != state.here.star }.randomOrNull(dice)
    }

    private companion object {
        const val FASTEST = 0xC5
        const val JUMP = 0xF8
        const val BODY = 1
    }
}
