package dev.pelotasplus.frontier

import dev.pelotasplus.frontier.draw.Colours
import dev.pelotasplus.frontier.galaxy.Place
import dev.pelotasplus.frontier.galaxy.StarNumber
import dev.pelotasplus.frontier.game.Rules
import dev.pelotasplus.frontier.numbers.Moment
import dev.pelotasplus.frontier.rules.*
import kotlin.random.Random
import kotlin.test.*

/** Jumps that are refused, go wrong, or lead to an odd star; and a night without money. */
class JumpTest {
    private val sol = StarNumber(0xA925C600.toInt())
    private val ross = StarNumber(0xA925C5C1.toInt())

    /** Alone in deep space near Sol with a good drive, a full tank and Ross 154 as the goal. */
    private fun rules(seed: Int = 1) = Rules(State.of(Original.program, Colours()), Recorded.scenery).apply {
        with(state) {
            now = Moment(0x11D5A0, 0).let { (it.day.toLong() shl 32) }
            val facts = checkNotNull(scenery.galaxy.facts(sol))
            here.star = sol.bits
            here.x = facts.place.x
            here.y = facts.place.y
            here.z = facts.place.z
            world.ship = 0x72
            things[0x72].put8(0x5D, 0x72)
            fill(things[0x72], 0x20)
            ourShip = things[0x72]
            things[0x72].flag = 0x4F
            things[0x72].drive = 3
            hold.goods[Hold.HYDROGEN] = 20
            cockpit.height = Int.MAX_VALUE
            Random(seed).nextBytes(8).copyInto(world.data, DICE)
            jumps.choose(checkNotNull(scenery.galaxy.facts(ross)))
            panel.jumpChosen = 1
        }
    }

    private val DICE = 0x1FD9
    private fun dice(of: State) = of.world.data.copyOfRange(DICE, DICE + 8).toList()

    /** Nothing is to change but the words that every try writes: the fines, how far, and to where. */
    private fun isRefused(change: Rules.() -> Unit) = with(rules()) {
        change()
        val before = state.snapshot()
        jumps.start(false)
        val found = Performer.differences(state.snapshot(), before, listOf(0x53A1..0x53A2, 0x2101..0x2104, 0x5175..0x5180))
        assertEquals(emptyList(), found)
        assertEquals(Doing.BY_HAND, state.world.state)
        assertTrue(state.said.isEmpty(), "the original says nothing")
    }

    @Test fun noStarChosen() = isRefused { state.panel.jumpChosen = 0 }

    @Test fun noDrive() = isRefused { state.ship.drive = 0 }

    @Test fun noFuel() = isRefused { state.hold.goods[Hold.HYDROGEN] = 0 }

    @Test fun outOfRange() = isRefused { state.goal.away = 5000 }

    @Test fun noDistance() = isRefused { state.goal.away = 0 }

    @Test fun tooNearAPlanet() = isRefused { state.cockpit.height = 0xB71AFF }

    @Test fun farEnoughFromAPlanet() = with(rules()) {
        state.cockpit.height = 0xB71B00
        jumps.start(false)
        assertEquals(Doing.JUMPING, state.world.state)
    }

    @Test fun twiceF8() = with(rules()) {
        jumps.start(false)
        val before = state.snapshot()
        jumps.start(false)
        assertContentEquals(before, state.snapshot())
    }

    @Test fun forcedWrong() {
        val texts = HashMap<Int, Int>()
        for (seed in 1..200) with(rules(seed)) {
            jumps.start(true)
            assertTrue(state.world.state == Doing.JUMPING || state.world.state == Doing.GONE, "seed $seed: ${state.world.state}")
            state.said.firstOrNull()?.let { texts.merge(it.text, 1, Int::plus) }
            if (state.world.state == Doing.JUMPING) {
                jumps.arrive()
                assertEquals(Doing.BY_HAND, state.world.state)
            }
        }
        assertTrue(setOf(0x98AF, 0x98B0).all { it in texts }, "$texts")
    }

    /** No recording has a star beside the place where a wrong jump ends. The limit is met on both sides, and beside a star we arrive there. */
    @Test fun aStarNearDeepSpaceBecomesTheGoal() {
        val next = StarNumber(sol.square, 1)
        val near = ArrayList<Int>()
        val far = ArrayList<Int>()
        for (seed in 1..30_000) with(rules(seed)) {
            val galaxy = scenery.galaxy
            jumps.choose(checkNotNull(galaxy.facts(next)))
            state.goal.away = 100
            jumps.start(true)
            val outcome = state.said.firstOrNull()?.text
            val deep = with(state.here) { Place(x, y, z) }
            val nearest = generateSequence(0) { it + 1 }.map { galaxy.facts(StarNumber(sol.square, it)) }.takeWhile { it != null }.minOf { galaxy.distance(it!!.place, deep) }
            val isThere = state.here.before == sol.bits
            if (isThere) {
                near += nearest
                assertEquals(state.goal.star, state.here.star)
                assertTrue(outcome in 0x98AE..0x98B0, "$outcome")
            } else if (state.world.state == Doing.JUMPING && galaxy.distance(checkNotNull(galaxy.facts(next)).place, deep) > 0) far += nearest
        }
        // Lengths are rounded: none lies between these two, so any limit from 78 to 83 is the same.
        assertEquals(78, near.max())
        assertEquals(84, far.min())
    }

    @Test(timeout = 20_000) fun anEndlessStar() = with(rules()) {
        val star = StarNumber(Reference.cases("endless").first().bits("number"))
        jumps.choose(checkNotNull(scenery.galaxy.facts(star)))
        state.goal.away = 100
        jumps.start(false)
        assertEquals(star.bits, state.here.star)
        assertTrue(state.things.any { it.flag != 0 && it.mover == 1 }, "at least the star is there")
        jumps.arrive()
        assertEquals(Doing.BY_HAND, state.world.state)
    }

    /** A hundred nights with nothing to pay them: UNTIL STEP 5 that is no crime. */
    @Test fun noFineInPeace() = with(rules()) {
        isPeaceful = true
        state.world.state = Doing.BERTHED
        state.career.money = 0
        repeat(100) {
            state.world.day++
            state.events(0x0F, state.ship)
            assertFalse(events.isOver)
        }
        assertEquals(0, state.law.fine)
    }

    /** The same dice as in the original, and nobody is left who hunts us. */
    @Test fun peacefulTrafficThrowsTheSameDice() {
        val calls = Reference.calls("jumps")
        val ordinary = calls.cases.filter { it.call == "ordinary" }
        assertEquals(255, ordinary.size)
        val rules = Performer().rules
        rules.traffic.isPeaceful = true
        var hunters = 0
        for (call in ordinary) {
            val before = calls.before(call)
            val theirs = State.of(Original.program).apply { load(call.after.over(before)) }
            rules.state.load(before)
            val old = rules.state.things.map { it.flag }
            rules.traffic.ordinary()
            assertEquals(dice(theirs), dice(rules.state), "$call")
            fun made(state: State) = state.things.filter { old[it.slot] == 0 && it.flag != 0 && it.mover == 11 && it.goal == state.world.ship }
            assertTrue(made(rules.state).isEmpty(), "$call")
            hunters += made(theirs).size
        }
        assertTrue(hunters > 100, "$hunters")
    }
}
