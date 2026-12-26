package dev.pelotasplus.frontier

import dev.pelotasplus.frontier.game.Rules
import dev.pelotasplus.frontier.rules.Port
import dev.pelotasplus.frontier.rules.Question
import dev.pelotasplus.frontier.rules.Said
import dev.pelotasplus.frontier.rules.State
import dev.pelotasplus.frontier.rules.flight.Hurts
import dev.pelotasplus.frontier.rules.trade.Yard
import dev.pelotasplus.frontier.rules.travel.Afar
import java.util.Base64

/** Does what a recorded call of the original did, and says what is not the same afterwards. */
class Performer {
    val state = State.of(Original.program)
    val rules = Rules(state, Recorded.scenery)
    private val hurts = ArrayList<List<Long>>()
    private val offences = ArrayList<Long>()
    private val events = ArrayList<Long>()

    /** Whether damage is done in this call, or only noted; and whether others hear what happens. */
    private var isReal = false
    private var areTold = false

    /** Whether the police note what is done in this call. */
    private var isPoliced = false

    init {
        val police = state.offences
        state.offences = { number, station -> if (isPoliced) police(number, station) else offences += number.toLong() }
        state.events = { number, about ->
            events += number.toLong()
            if (areTold) rules.events.send(number, about)
        }
        rules.contact.hurts = Hurts { thing, force, by ->
            hurts += listOf(thing.slot.toLong(), force.toLong(), by.toLong())
            !isReal || rules.damage.hurt(thing, force, by)
        }
    }

    /** Who wants to know what was said, with the state before it. */
    var hears: (Said, ByteArray) -> Unit = { _, _ -> }

    /** What is wrong with these calls. */
    fun wrong(set: Calls, calls: List<Call> = set.cases): List<String> = calls.mapNotNull { call ->
        base = set.bases[call.base]
        val before = set.before(call)
        state.load(before)
        state.said.clear()
        hurts.clear()
        offences.clear()
        events.clear()
        isReal = call.call in REAL
        areTold = call.call !in NOTED
        isPoliced = call.call in POLICED
        val gives = try {
            perform(call.call, call.args)
        } catch (e: IllegalStateException) {
            return@mapNotNull "$call: $e"
        } catch (e: IndexOutOfBoundsException) {
            return@mapNotNull "$call: ${e.stackTraceToString().take(600)}"
        }
        val told = mapOf("gives" to gives, "said" to state.said.map { it.text.toLong() }, "hurts" to hurts, "offences" to offences, "events" to events)
        val found = differences(state.snapshot(), call.after.over(before), set.skipped + call.left) +
            call.told.mapNotNull { (key, value) -> if (told[key] == value) null else "$key ${told[key]}, not $value" }
        // Every message can be read: it has the values that its text asks for.
        for (said in state.said) {
            state.texts.expand(said.text, said.values)
            hears(said, before)
        }
        if (found.isEmpty()) null else "$call: ${found.take(6).joinToString("; ")}"
    }

    /** A visit to a port, or a talk by radio: what was chosen, what was said to it, and whether the game was over. */
    private fun visit(isByRadio: Boolean, asked: IntArray, steps: List<*>): Any {
        val told = ArrayList<Any>()
        fun tell(what: Int) {
            val (below, others) = state.said.partition { it.isBelow }
            told.add(listOf(what.toLong(), below.map { state.texts.expand(it.text, it.values).toString(Charsets.ISO_8859_1) }))
            state.said.clear()
            state.said.addAll(others)
        }
        state.law.question = Question(asked[0], asked[1], asked[2])
        rules.desk.isOver = false
        if (isByRadio) rules.radio.open() else rules.desk.open()
        tell(0)
        for (step in steps) {
            val how = (step as List<*>)[0]
            val what = step.drop(1).map { (it as Long).toInt() }
            val text = if (how == "choose") rules.desk.rows[what[0]].text else 0
            when (how) {
                "choose" -> rules.desk.choose(what[0], what[1], what[2])
                "turn" -> rules.desk.turn(what[0])
                "back" -> rules.desk.back()
                "again" -> rules.desk.again()
                "new_day" -> rules.market.newDay()
                "radio_passes" -> rules.radio.pass(what[0])
                "key" -> rules.desk.key(what[0], 0xFFFF)
                "letter" -> if (!rules.desk.key(what[0])) {
                    // Slot 01c0: the key waits for others.
                    state.loop.waitingKey = what[0]
                    state.devices.refusal = 0
                }
                else -> error("No step $how")
            }
            tell(text)
        }
        return listOf(told, rules.desk.isOver)
    }

    private var base: ByteArray? = null

    private fun perform(name: String, args: List<Any?>): Any? {
        fun long(n: Int) = args[n] as Long
        fun int(n: Int) = long(n).toInt()
        fun thing(n: Int = 0) = state.things[int(n)]
        fun ints(n: Int) = (args[n] as List<*>).map { (it as Long).toInt() }.toIntArray()
        fun quiet(what: Unit): Any? = null
        fun ends(isOver: Boolean): Any? = if (isOver) "the end of the game" else null
        return with(rules) { when (name) {
            "turn" -> quiet(laws.turn(thing(), int(1), int(2), int(3) != 0))
            "push" -> quiet(laws.push(thing(), int(1)))
            "push_freely" -> quiet(laws.pushFreely(thing(), int(1)))
            "gravity" -> quiet(laws.gravity(thing(), int(1)))
            "change_parent" -> quiet(laws.changeParent(thing()))
            "missing_speed" -> laws.missingSpeed(thing(), int(1)).longs()
            "limited" -> quiet(laws.limited(thing(), ints(1)))
            "move" -> quiet(laws.move(thing(), long(1)))
            "turn_by_push" -> quiet(laws.turnByPush(thing()))
            "turn_towards" -> quiet(courses.turnTowards(thing()))
            "turn_away" -> quiet(courses.turnAway(thing()))
            "roll_level" -> quiet(courses.rollLevel(thing()))
            "level_with" -> quiet(courses.levelWith(thing(), thing(1), int(2) != 0))
            "approach" -> courses.approach(thing(), thing(1), int(2)).let { listOf(it.push.longs(), it.exponent.toLong()) }
            "fly_to" -> courses.flyTo(thing(), thing(1), int(2)).let { listOf(it.push.longs(), it.exponent.toLong()) }
            "touch" -> contact.touching(thing(), int(1) != 0).let {
                listOf(it.bits.toLong(), (it.other?.slot ?: 0).toLong(), it.distance.toUInt().toLong(), it.point.toLong())
            }
            "hurt" -> { contact.hurts.hurt(thing(), int(1), int(2)); null }
            "hit" -> contact.hurts.hurt(thing(), int(1), int(2))
            "pass" -> quiet(ourShip.pass(int(0)))
            "slowly" -> quiet(ourShip.slowly(int(0), int(1)))
            "stage" -> ends(stages.pass { false })
            "order" -> { orders.take(int(0)); null }
            "may_start" -> ends(orders.mayStart())
            "commands" -> { if (!orders.take(int(0))) state.loop.waitingKey = int(0); null }
            "home" -> quiet(capsule.comesHome())
            "remains" -> {
                var hidden = int(0)
                !stages.remains { hidden-- > 0 }
            }
            "lost" -> quiet(endings.vanish(state.ship, int(0)))
            "fire" -> { guns.fire(thing(), int(1)); null }
            "shoot" -> quiet(trigger.pass())
            "launch" -> missiles.launch(thing(), int(1), int(2))
            "ecm" -> quiet(missiles.disturb(thing()))
            "bomb" -> quiet(missiles.bomb(thing()))
            "acts" -> quiet(ships.think(int(0), int(1)))
            "moves" -> quiet(ships.pass(int(0)))
            "ray" -> ray.cast(thing(), ints(1), long(2).toULong(), int(0), int(3), ints(4))?.let { hit ->
                listOf(hit.distance.toLong(), hit.slot.toLong(), hit.short.toLong() and 0xFFFF, hit.exponent.toLong() and 0xFFFF,
                    listOf(hit.mark.toLong(), hit.before.toLong()), hit.place?.toList(), hit.outerPlace?.toList())
            }
            "think" -> quiet(ships.think(int(0), int(1)))
            "steered" -> quiet(ships.pass(int(0)))
            "measure" -> reach.measure(thing(), int(1), int(2) != 0).let {
                listOf(it.isPossible, it.farthest.toUInt().toLong(), it.time.toUInt().toLong(), it.fuel.toLong() and 0xFFFF, it.reach?.toLong())
            }
            "price" -> market.price(int(0)).toLong()
            "stock" -> market.stock(int(0)).toLong()
            "market_arrives" -> quiet(market.arrive())
            "market_day" -> quiet(market.newDay())
            "advert" -> quiet(boards.one(Port(state.world.data, int(0)), int(1)))
            "offer" -> quiet(offers.one())
            "offers_age" -> quiet(offers.newDay())
            "ordinary" -> quiet(traffic.ordinary())
            "arrive" -> quiet(jumps.arrive())
            "start" -> {
                val stack = args[1] as Map<*, *>
                afar.stackPointer = (stack["stack"] as Long?)?.toInt() ?: Afar.STACK
                jumps.leftovers = (stack["list"] as String?)?.let { Base64.getDecoder().decode(it) } ?: ByteArray(0)
                quiet(jumps.start(int(0) != 0))
            }
            "trade" -> trade.trade(Port(state.world.data, int(0)), int(1), args[2] as Boolean, int(3)).toLong()
            "fit" -> yard.fit(int(0), args.getOrNull(1)?.let { int(1) })?.toLong()
            "remove" -> yard.remove(int(0), args.getOrNull(1)?.let { int(1) })?.toLong()
            "repairs" -> yard.repairs().map { listOf(it.text.toLong(), it.what?.toLong(), it.cost.toLong()) }
            "repair" -> yard.repair(int(0), args.getOrNull(1)?.let { int(1) })?.toLong()
            "service" -> yard.service(Yard.Service.valueOf((args[0] as String).uppercase())).toLong()
            "worth" -> yard.worth().toLong()
            "ships" -> yard.ships(Port(state.world.data, int(0))).map { ship ->
                listOf(ship.model, ship.number, ship.price, ship.toPay, ship.name, ship.tonnes).map { it.toLong() }
            }
            "exchange" -> yard.exchange(Port(state.world.data, int(0)), int(1), int(2)).toLong()
            "jettison" -> { cargo.jettison(int(0)); written() }
            "refuel" -> { cargo.refuel(); written() }
            "offence" -> { police.note(int(0), if (int(1) == 0) null else thing(1)); null }
            "made" -> { shipyard.make(int(0), thing(1), int(2)); null }
            "traffic_event" -> quiet(traffic.event(int(0)))
            "police_start" -> { police.comes(); written() }
            "police_count" -> { police.counts(); written() }
            "docked" -> { days.docked(); written() }
            "searched" -> { searched(int(0)); written() }
            "night" -> days.newDay().let { listOf(it, (written() as List<*>)[1]) }
            // Its answers are no letters in the recording, only numbers of texts.
            "to_launch" -> listOf(orders.mayStart(), emptyList<Any>())
            "row" -> listOf(status.key(int(0)), (written() as List<*>)[1])
            "promote" -> listOf(ranks.promote(int(0), int(1), int(2)), (written() as List<*>)[1])
            "profile" -> listOf((listOf(ranks.rating) + ranks.legal).map { it.toLong() }, (written() as List<*>)[1])
            "taken" -> { roster.take(int(0), int(1), int(2), int(3), int(4)); written() }
            "dismiss" -> { crew.dismiss(int(0)); written() }
            "contract_event" -> { careers.event(int(0)); written() }
            "settle" -> { careers.settle(); written() }
            "photograph" -> { missions.photograph(); written() }
            "leaves_base" -> { missions.leavesBase(int(0)); written() }
            "set_down" -> { mining.setDown(); written() }
            "load" -> { mining.load(int(0)); written() }
            "aim_at" -> { mining.aimAt(int(0)); written() }
            "mining_event" -> { mining.event(int(0)); written() }
            "mining_moves" -> { mining.moves(int(0)); written() }
            "mining_lost" -> { mining.isGone(thing()); written() }
            "walk" -> visit(args[0] as Boolean, ints(1), args[2] as List<*>)
            else -> error("No call $name")
        } }
    }

    /** The answer of el2m15 to an event. */
    private fun searched(number: Int) = when (number) {
        1 -> {
            state.law.policeOut = 0
            state.law.isPoliceCalled = false
        }
        5 -> rules.days.search()
        0x11 -> state.offences(8, null)
        else -> Unit
    }

    /** What was said, in words, as the calls about contracts have it. */
    private fun written(): Any = listOf(null, state.said.map { said ->
        listOf(said.sender?.toString(Charsets.ISO_8859_1).orEmpty(), state.texts.expand(said.text, said.values).toString(Charsets.ISO_8859_1))
    })

    private fun IntArray.longs() = map { it.toLong() }

    companion object {
        private val REAL = setOf("hurt", "hit", "acts", "moves", "lost", "remains", "shoot", "launch", "ecm", "bomb", "commands", "home")
        private val NOTED = setOf("stage", "order", "may_start", "walk", "jettison", "row", "docked", "night", "to_launch", "searched", "police_start", "police_count",
            "promote", "profile", "taken", "dismiss", "contract_event", "settle", "photograph", "leaves_base",
            "set_down", "load", "aim_at", "mining_event", "mining_moves", "mining_lost")
        private val POLICED = setOf("walk", "offence", "searched")
        private const val POOL = 0x74 + 0x60 + 114 * 286

        /** From, and how many bytes, in the data segment; behind the things in a snapshot. */
        private val PARTS = listOf(0x380 to 0x400, 0x1F78 to 0x1008, 0x4600 to 0x1600, 0x8700 to 0x400, 0x2F80 to 0x1680)

        /** What is not the same in two snapshots; [open] are places in the data segment that nobody reads again. */
        fun differences(ours: ByteArray, theirs: ByteArray, open: List<IntRange>): List<String> {
            if (ours.contentEquals(theirs)) return emptyList()
            return ours.indices.filter { ours[it] != theirs[it] }.mapNotNull { at -> placeOf(at, open)?.let { "$it: ${hex(ours[at])}, not ${hex(theirs[at])}" } }
        }

        private fun hex(b: Byte) = (b.toInt() and 0xFF).toString(16)

        private fun placeOf(at: Int, open: List<IntRange>): String? {
            if (at < 0x74) return "flag of ${at.toString(16)}h"
            if (at < 0x74 + 0x60) return "thing 0 + ${(at - 0x74).toString(16)}h"
            if (at < POOL) return (at - 0x74 - 0x60).let { "thing ${(it / 286 + 1).toString(16)}h + ${(it % 286).toString(16)}h" }
            var left = at - POOL
            for ((from, size) in PARTS) {
                if (left < size) return (from + left).let { place -> if (open.any { place in it }) null else "DS:${place.toString(16)}" }
                left -= size
            }
            return "past the end"
        }
    }
}
