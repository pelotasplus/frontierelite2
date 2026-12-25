package dev.pelotasplus.frontier

import dev.pelotasplus.frontier.draw.view.Ray
import dev.pelotasplus.frontier.galaxy.SpaceObject
import dev.pelotasplus.frontier.rules.State
import dev.pelotasplus.frontier.rules.flight.Contact
import dev.pelotasplus.frontier.rules.flight.Courses
import dev.pelotasplus.frontier.rules.flight.Laws
import dev.pelotasplus.frontier.rules.ships.*

/** Does what a recorded call of the original did, and says what is not the same afterwards. */
class Performer {
    val state = State.of(Original.program)
    private val laws = Laws(state)
    private val contact = Contact(state, laws)
    private val ray = Ray(state.world, state.numbers, state.shapes)
    private val courses = Courses(state, laws, ray)
    private val reach = Reach(state, Recorded.scenery.galaxy)
    private val berths = Berths(state)
    private val endings = Endings(state, berths)
    private val upkeep = Upkeep(state, laws)
    private val loose = Loose(state, laws, contact, upkeep, endings)
    private val fights = Fights(state, laws, courses, upkeep)
    private val ships = Ships(state, laws, courses, contact, Autopilot(state, laws, courses, contact, upkeep, berths, reach, endings), fights, loose)
    private val hurts = ArrayList<List<Long>>()
    private val offences = ArrayList<Long>()

    /** What a rule wanted that is not there yet: such a call must not pass by luck. */
    private class NotYet(what: String) : RuntimeException(what)

    init {
        endings.lost = object : Lost {
            override fun told(slot: Int, isGone: Boolean) = throw NotYet("lost")
        }
        fights.weapons = object : Weapons {
            override fun fire(ship: SpaceObject, mounting: Int) = throw NotYet("fire")
            override fun launch(ship: SpaceObject, pylon: Int, at: Int) = throw NotYet("launch")
            override fun disturb(ship: SpaceObject) = throw NotYet("disturb")
            override fun bomb(ship: SpaceObject) = throw NotYet("bomb")
        }
        state.offences = { number, _ -> offences += number.toLong() }
        contact.hurts = dev.pelotasplus.frontier.rules.flight.Hurts { thing, force, by -> hurts += listOf(thing.slot.toLong(), force.toLong(), by.toLong()) }
    }

    /** The calls that wanted something of a later task. */
    val heldBack = ArrayList<Call>()

    /** What is wrong with these calls. */
    fun wrong(set: Calls, calls: List<Call> = set.cases): List<String> = calls.mapNotNull { call ->
        val before = set.before(call)
        state.load(before)
        state.said.clear()
        hurts.clear()
        offences.clear()
        val gives = try {
            perform(call.call, call.args)
        } catch (e: NotYet) {
            heldBack += call
            return@mapNotNull null
        } catch (e: IllegalStateException) {
            return@mapNotNull "$call: $e"
        } catch (e: IndexOutOfBoundsException) {
            return@mapNotNull "$call: ${e.stackTraceToString().take(600)}"
        }
        val told = mapOf("gives" to gives, "said" to state.said.map { it.text.toLong() }, "hurts" to hurts, "offences" to offences)
        val found = differences(state.snapshot(), call.after.over(before), set.skipped + call.left) +
            call.told.mapNotNull { (key, value) -> if (told[key] == value) null else "$key ${told[key]}, not $value" }
        if (found.isEmpty()) null else "$call: ${found.take(6).joinToString("; ")}"
    }

    private fun perform(name: String, args: List<Any?>): Any? {
        fun long(n: Int) = args[n] as Long
        fun int(n: Int) = long(n).toInt()
        fun thing(n: Int = 0) = state.things[int(n)]
        fun ints(n: Int) = (args[n] as List<*>).map { (it as Long).toInt() }.toIntArray()
        fun quiet(what: Unit): Any? = null
        return when (name) {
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
            "hurt" -> quiet(contact.hurts.hurt(thing(), int(1), int(2)))
            "ray" -> ray.cast(thing(), ints(1), long(2).toULong(), int(0), int(3), ints(4))?.let { hit ->
                listOf(hit.distance.toLong(), hit.slot.toLong(), hit.short.toLong() and 0xFFFF, hit.exponent.toLong() and 0xFFFF,
                    listOf(hit.mark.toLong(), hit.before.toLong()), hit.place?.toList(), hit.outerPlace?.toList())
            }
            "think" -> quiet(ships.think(int(0), int(1)))
            "steered" -> quiet(ships.pass(int(0)))
            "measure" -> reach.measure(thing(), int(1), int(2) != 0).let {
                listOf(it.isPossible, it.farthest.toUInt().toLong(), it.time.toUInt().toLong(), it.fuel.toLong() and 0xFFFF, it.reach?.toLong())
            }
            else -> error("No call $name")
        }
    }

    private fun IntArray.longs() = map { it.toLong() }

    companion object {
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
