package dev.pelotasplus.frontier

import dev.pelotasplus.frontier.game.Game
import dev.pelotasplus.frontier.game.Pages
import dev.pelotasplus.frontier.game.Rules
import dev.pelotasplus.frontier.game.Screens
import dev.pelotasplus.frontier.galaxy.StarNumber
import dev.pelotasplus.frontier.rules.State
import dev.pelotasplus.frontier.rules.fitted
import dev.pelotasplus.frontier.screens.Input
import java.security.MessageDigest
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals

/** The pages take their keys, but nothing is drawn: drawing would take dice. The model has no pointer, so that stays as it is. */
class KeysOnly(private val rules: Rules) : Screens {
    private val pages = Pages(rules)
    // A journey may start from any page.
    init { rules.orders.opensView = {} }

    override fun opens(key: Int): Boolean {
        val pointer = rules.state.cockpit.pointer
        return pages.opens(key).also { rules.state.cockpit.pointer = pointer }
    }
    override fun view(key: Int) = pages.view(key)
    override fun key(key: Int) = pages.key(key)
}

/** One of the long flights of tools/journeys.py: what the player does, and what comes of it. */
class Journey(private val case: Case, screens: (Rules) -> Screens = { NoScreens }) {
    val name = case.name
    private val skip = ranges(case.list("skip"))
    private val sums = case.list("sums").map { it.jsonPrimitive.content }
    private val does = case.json.getValue("does").jsonObject.mapKeys { it.key.toInt() }
    private val whole = case.json.getValue("states").jsonObject.mapKeys { it.key.toInt() }
    private val isOver = case.text("over") == "true"
    val passes get() = sums.size

    private val rules = Rules(State.of(Original.program), Recorded.scenery).apply {
        state.load(case.bytes("start"))
        jumps.leftovers = case.bytes("list")
    }
    val game = Game(rules, screens(rules))

    /** What is done before pass [n], and the key that is left for it. */
    fun act(n: Int): Int {
        var key = 0
        val state = rules.state
        for (one in does[n]?.list.orEmpty()) {
            val args = one.list
            fun int(at: Int) = args[at].bits
            when (val what = args[0].jsonPrimitive.content) {
                "key" -> key = int(1)
                "poke" -> unpack(args[2].jsonPrimitive.content).copyInto(state.world.data, int(1))
                "target" -> state.world.target = int(1)
                "fit" -> state.ship.fitted = state.ship.fitted or int(1)
                "near" -> state.things[int(1)].put8(0x5F, int(2))
                "launch" -> rules.orders.mayStart()
                "dock" -> rules.orders.askToDock(state.things[int(1)])
                "star" -> {
                    rules.jumps.choose(checkNotNull(rules.scenery.galaxy.facts(StarNumber(int(1)))))
                    state.panel.jumpChosen = 1
                }
                else -> error("What is $what?")
            }
        }
        return key
    }

    fun pass(n: Int) = game.pass(Input(keys = listOf(act(n)).filter { it != 0 }), 2)

    /** The state with zeros where nothing is compared. */
    private fun cleared(): ByteArray {
        rules.messages.put()
        val data = rules.state.world.data
        val before = data.copyOf()
        for (place in skip) data.fill(0, place.first, place.last + 1)
        return rules.state.snapshot().also { before.copyInto(data) }
    }

    /** To the end, each pass the same; what is not, told by the next state that is kept whole. */
    fun fly() {
        var wrongSince = -1
        for (n in sums.indices) {
            pass(n)
            val ours = cleared()
            if (wrongSince < 0 && MessageDigest.getInstance("SHA-1").digest(ours).toHexString() != sums[n]) wrongSince = n
            val theirs = whole[n]?.let { unpack(it.jsonPrimitive.content) } ?: continue
            if (wrongSince >= 0) throw AssertionError("$name: other than the model since pass $wrongSince; at $n: ${Performer.differences(ours, theirs, emptyList()).take(60)}")
        }
        assertEquals(isOver, game.isOver, name)
    }
}

class JourneysTest {
    private val journeys = Reference.head("journeys", "step5").list("cases").map { Case(it.obj) }

    private val livings = Reference.head("livings", "step6").list("cases").map { Case(it.obj) }

    private fun all(journeys: List<Case>, many: Int, passes: Int, screens: (Rules) -> Screens) {
        assertEquals(many, journeys.size)
        val wrong = journeys.mapNotNull { case -> runCatching { Journey(case, screens).fly() }.exceptionOrNull()?.let { "${case.name}: ${it.message?.take(1500)} ${it.stackTrace.take(3)}" } }
        assertEquals(emptyList(), wrong)
        assertEquals(passes, journeys.sumOf { it.list("sums").size })
    }

    @Test fun everyJourney() = all(journeys, 9, 17_572) { NoScreens }

    /** From the first word about it to the pay. */
    @Test fun everyLiving() = all(livings, 3, 8276, ::KeysOnly)
}
