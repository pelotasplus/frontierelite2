package dev.pelotasplus.frontier.rules.ships

import dev.pelotasplus.frontier.galaxy.SpaceObject
import dev.pelotasplus.frontier.rules.*
import dev.pelotasplus.frontier.rules.flight.Contact
import dev.pelotasplus.frontier.rules.flight.Courses
import dev.pelotasplus.frontier.rules.flight.Laws

/** All that module 11 moves: other ships and what drifts about. [think] is its entry 6, some times a second; [pass] its entry 5, once for each picture. */
class Ships(
    private val state: State, private val laws: Laws, private val courses: Courses, private val contact: Contact, private val autopilot: Autopilot,
    private val fights: Fights, private val loose: Loose, private val guns: Guns, private val missiles: Missiles,
) {
    /** DS:464d: for how long is thought. */
    private var thinkingFor by state.data.i32(0x464D)

    fun think(slot: Int, units: Int) {
        thinkingFor = units
        val thing = state.things[slot]
        when (thing.order) {
            Order.FOLLOW, Order.CHASE, Order.CLOSE, Order.PASS_BY, Order.NEW_AIM, Order.SHAKE_OFF -> fights.think(thing, units)
            Order.TUFT, Order.STONE, Order.DUST, Order.THROWN_OUT, Order.DRIFTING -> loose.think(thing, units)
            Order.MISSILE -> missiles.think(thing, units)
            Order.MINE -> Unit
            else -> autopilot.think(thing, units)
        }
    }

    /** el2m11:0e6b: to the clock's time. */
    fun pass(slot: Int) {
        val thing = state.things[slot]
        val step = state.since(thing)
        val now = thing.order
        thing.time = state.now
        when (now) {
            Order.CHASE -> {
                sail(thing, step)
                guns.fire(thing, 0)
            }
            in SAILING -> sail(thing, step)
            Order.MISSILE, Order.MINE -> missiles.pass(thing, step)
            Order.DOCK -> drawnOn(thing, step)
            else -> loose.pass(thing, step)
        }
    }

    /** el2m11:13d5: one step of a ship that flies. */
    private fun sail(ship: SpaceObject, step: Long) {
        val low = step.toInt()
        ship.restsLeft = 0
        laws.gravity(ship, low)
        laws.push(ship, low)
        laws.turn(ship, low, low)
        laws.move(ship, step)
        clocks(ship)
        if (ship.smokes != 0) loose.smoke(ship, ship.place)
        val touch = contact.touching(ship, isHard = true)
        if (ship.order == Order.LAST_WAY && touch.bits and Contact.LANDED != 0 && touch.bits and Contact.IN_DOCK != 0) {
            autopilot.through(ship, touch.other ?: return)
        }
    }

    /** el2m11:14a7: its guns, and its wheels, which are down near a port. */
    private fun clocks(ship: SpaceObject) {
        val step = state.world.step.toUInt().toLong()
        if (ship.reload != 0) ship.reload = maxOf(ship.reload - step, 0).toInt()
        val half = step shr 1
        if (ship.order > Order.CLOUD_IN) ship.door = minOf(ship.door + half, 0xFFFF).toInt()
        else if (ship.order <= Order.SHAKE_OFF) ship.door = maxOf(ship.door - half, 0).toInt()
    }

    /** el2m11:1358: to its place in the station. */
    private fun drawnOn(ship: SpaceObject, step: Long) {
        val station = state.things[ship.goal]
        if (station.traits and Trait.INSIDE != 0) return
        courses.levelWith(ship, station, isWhole = true)
        val way = laws.between(ship, station)
        ship.speed = IntArray(3) { way[it].toInt() shr 7 }
        laws.move(ship, step)
    }

    private companion object {
        val SAILING = setOf(
            Order.FLY, Order.FOLLOW, Order.CLOSE, Order.PASS_BY, Order.NEW_AIM, Order.WAIT_BESIDE, Order.LEAVE, Order.START, Order.DELIVER, Order.SHAKE_OFF,
            Order.ASK_OUT, Order.LAST_WAY,
        )
    }
}
