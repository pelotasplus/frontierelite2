package dev.pelotasplus.frontier.rules.travel

import dev.pelotasplus.frontier.draw.view.Scenery
import dev.pelotasplus.frontier.galaxy.Facts
import dev.pelotasplus.frontier.galaxy.Leftovers
import dev.pelotasplus.frontier.galaxy.Orbits
import dev.pelotasplus.frontier.galaxy.Origin
import dev.pelotasplus.frontier.galaxy.Place
import dev.pelotasplus.frontier.galaxy.SpaceObject
import dev.pelotasplus.frontier.galaxy.StarNumber
import dev.pelotasplus.frontier.galaxy.StarSystem
import dev.pelotasplus.frontier.galaxy.SystemBuilder
import dev.pelotasplus.frontier.numbers.Moment
import dev.pelotasplus.frontier.numbers.s16
import dev.pelotasplus.frontier.rules.*
import dev.pelotasplus.frontier.rules.own.Around
import dev.pelotasplus.frontier.rules.own.Jumps
import dev.pelotasplus.frontier.rules.ships.Berths
import dev.pelotasplus.frontier.rules.ships.Endings
import dev.pelotasplus.frontier.rules.ships.Loose
import dev.pelotasplus.frontier.rules.ships.Reach
import dev.pelotasplus.frontier.rules.trade.Days

/** The jump to another star, what goes wrong with it, and the arrival (el2m16). */
class Hyperspace(
    private val state: State, private val scenery: Scenery, private val orbits: Orbits, private val reach: Reach, private val afar: Afar,
    private val loose: Loose, private val endings: Endings, private val days: Days,
) : Jumps {
    private val world = state.world
    private val here = state.here
    private val goal = state.goal
    private val dice = state.dice
    private val galaxy = scenery.galaxy
    private val builder = with(scenery) { SystemBuilder(state.program, numbers, names) }
    private val drives = state.program["el2m16"]

    /** What the maker of systems finds in its list; nothing in the app. */
    internal var leftovers = ByteArray(0)

    /** How far the last jump and the hold leave us to go, in hundredths of a light year. */
    val reachShown: Int get() = reach.shown

    private val deep get() = Place(here.x, here.y, here.z)

    // ------------------------------------------------------------- a new system

    /** el2m02:2537: a star becomes the goal. */
    fun choose(star: Facts) {
        goal.x = star.place.x
        goal.y = star.place.y
        goal.z = star.place.z
        goal.variant = star.variant
        goal.kind = star.kind
        val away = galaxy.distance(star.place, deep)
        goal.away = away
        goal.seed = star.seed
        goal.mass = star.mass
        goal.star = star.number.bits
        goal.description = star.description
        goal.story = star.story
        goal.population = star.population
        (star.name + 0).copyInto(state.stack)
        (galaxy.kindText(star) + 0).copyInto(state.stack, State.STAR_LINE)
        goal.needs = if (away == 0) 0 else reach.measure(state.ship, away).let { found ->
            if (found.fuel and 0x8000 != 0) 0xFFFF else if (found.isPossible) found.fuel else found.fuel or 0x8000
        }
    }

    /** Entry 7 of module 0: the bodies around the goal. The maker writes over an old [list], and what it counted stays in the memory. */
    fun system(list: ByteArray = ByteArray(0), axis: Int = 0): StarSystem {
        val star = StarNumber(goal.star)
        val origin = Origin(star, goal.seed, goal.mass, goal.population, goal.variant and 7, scenery.names.star(star.square.x, star.square.y, star.n))
        val old = world.data.copyOfRange(COUNTS, COUNTS + COUNTS_SIZE)
        return builder.build(origin, Leftovers(list = list, state = old, axis = axis)).also { system ->
            system.state.copyInto(world.data, COUNTS)
            system.dice?.let { (a, b) ->
                made[0] = a
                made[1] = b
            }
        }
    }

    /**
     * el2m16:03bd: the goal becomes the system where one is. ORIGINAL BUG: two things leak into a new system with one star. The
     * builder's list keeps old bytes ([leftovers]), and [axis], the last sum of a place, becomes the star's own orbit.
     */
    internal fun newSystem(axis: Int) {
        here.before3 = here.before2
        here.before2 = here.before
        here.before = here.star
        here.star = goal.star
        val system = system(leftovers, axis)
        here.stations = system.state[COUNTS_SIZE - 1].toInt() and 0xFF
        val free = (state.things.size - 1 downTo 1).filter { state.things[it].flag == 0 }
        for (body in orbits.objects(system, Moment(world.day, world.clock), free)) {
            val thing = state.things[body.slot]
            body.bytes.copyInto(thing.bytes)
            thing.flag = body.flag
        }
        // Stones fly about where there are few bodies.
        val few = 0x0C - system.majorBodies
        val part = made[0] ushr 16
        loose.mostStones = if (few > 0) ((8 * few * part ushr 16) * part ushr 16) else 0
        here.town = 0
    }

    /** DS:2021: what the dice of the maker of systems ended with. */
    private val made = state.data.longs(0x2021, 2)

    // ------------------------------------------------------------- the jump

    /** el2m16:070d. */
    private fun leave(ship: SpaceObject, axis: Int, exponent: Int) {
        afar.put(ship, axis, exponent)
        ship.placedAt = 0
        ship.speed = IntArray(3)
        ship.speedWanted = IntArray(3)
        state.cockpit.speedSet = 0
    }

    /** el2m16:049e. The original says nothing when it can not be. */
    override fun start(isForced: Boolean) {
        if (world.state != Doing.BY_HAND && world.state != Doing.LIFTING || state.panel.jumpChosen == 0) return
        if (state.cockpit.height.toUInt() < Around.JUMP_HEIGHT) return
        val ship = state.ship
        val travel = state.travel
        days.fineStays()
        travel.distance = goal.away
        travel.towards = goal.star
        val found = reach.measure(ship, goal.away, true)
        if (!found.isPossible) return
        world.jumpWhole = found.time
        ship.push = IntArray(3)
        reach.shown = checkNotNull(found.reach)
        state.time.due = state.now + (((found.time shr 16).toShort().toLong() shl 32) or found.time.rotateLeft(16).toUInt().toLong())
        world.state = Doing.JUMPING
        state.events(LEAVES, ship)
        state.time.passing = 0
        for (thing in state.things) thing.flag = 0
        ship.flag = 0x4F
        ship.space = 0
        ship.turning = 0
        ship.lookIn = 0
        world.target = 0
        state.cockpit.speaker = 0
        leave(ship, dice.below(0x2000) or 0x4000, AT_REACH)
        val isWrong = dice.raw() and 0xFFFF > SAFE_ABOVE
        if (isWrong || isForced) return goesWrong(ship, if (isWrong) WRONG_WAY else FORCED)
        state.events(COMES_ALONG, ship)
        newSystem(axis = ship.u16(0x3A))
        state.events(NEW_SYSTEM, ship)
        travel.orbitMapAway = 0x337FFF
        travel.orbitMapBody = 0x72
        intoClouds()
        days.fineWaits()
    }

    private fun intoClouds() {
        world.stageLeft = world.jumpWhole
        state.time.pace = TimeControl.IN_CLOUDS
        state.time.paceShift = TimeControl.IN_CLOUDS_SHIFT
    }

    /** el2m16:0611. The outcomes: 0 and 1 a system after all, 1 and 3 the drive wrecked, 6 the end, any other deep space. */
    private fun goesWrong(ship: SpaceObject, text: Int) {
        val outcome = deepSpace(OUTCOMES[dice.raw() and 15])
        if (outcome == 6) return endings.vanish(ship)
        if (outcome == 1 || outcome == 3) {
            wreck(ship)
            state.say(WRECKED)
        } else state.say(text)
        if (outcome == 0 || outcome == 1) {
            newSystem(axis = goal.z ushr 16)
            state.events(NEW_SYSTEM, ship)
            if (goal.away != 0) leave(ship, (goal.away and 0xFFFF) * 0x151 and 0xFFFF, 0x3F) else leave(ship, 0x5600, 0x39)
        }
        intoClouds()
    }

    /**
     * el2m02:289b, event 14h: somewhere else, and the star that is near, if any, becomes the goal. ORIGINAL BUG: with a star near,
     * the number of the outcome goes down by two on its way back.
     */
    private fun deepSpace(outcome: Int): Int {
        val x = dice.raw()
        val y = dice.raw()
        val z = dice.raw()
        fun within(at: Int, by: Int) = (at and 0xFFFF.inv()) or (at + by and 0xFFFF)
        here.x = if (outcome < 4) within(here.x, x) else here.x + (x shr 8)
        here.y = if (outcome < 4) within(here.y, y) else here.y + (y shr 8)
        here.z += s16(z)
        val star = StarNumber(here.star)
        goal.away = galaxy.facts(star)?.let { galaxy.distance(it.place, deep) } ?: 0
        if (outcome >= 4) return outcome
        for (n in 0..63) {
            val near = galaxy.facts(StarNumber(star.square, n)) ?: break
            if (galaxy.distance(near.place, deep) > NEAREST) continue
            choose(near)
            return outcome - 2 and 0xFF
        }
        return outcome
    }

    /** el2m16:06de: only the drive between planets is left. */
    private fun wreck(ship: SpaceObject) {
        val weight = s16(drives.u16(0xA7 + 8 * ship.drive) - 4)
        if (weight >= 0) {
            state.hold.add(Hold.RUBBISH, weight)
            state.hold.used += weight
            state.hold.room += weight
        }
        ship.drive = 1
        reach.shown = 0
    }

    // ------------------------------------------------------------- the arrival

    /** el2m03:302a: the clouds are over. Three stars ask for a permit. */
    override fun arrive() {
        world.state = Doing.BY_HAND
        state.normalSpeed()
        val ship = state.ship
        ship.time = state.now
        ship.turning = 0
        state.add(0x0A, ship, CLOUD)?.let { leavesCloud(ship, it) }
        val permit = PERMITS[here.star] ?: return
        if (state.career.permits ushr permit and 1 == 0) state.offences(NO_PERMIT, null)
    }

    private fun leavesCloud(ship: SpaceObject, cloud: SpaceObject) {
        ship.put16s(0, intArrayOf(0x7F00, 0, 0, 0, 0x7F00, 0, 0, 0, 0x7F00))
        ship.speed = intArrayOf(0, 0, 0x71B7)
        ship.speedWanted = IntArray(3)
        cloud.larger = 8
        cloud.put16(0x7A, 0xFFFF)
        cloud.order = Order.CLOUD_IN
        cloud.mover = ANOTHERS
        cloud.owner = OURS_FROM_BEFORE
        cloud.put16(0x74, 1)
        cloud.nextStar = here.before
        cloud.time += 0xFF9E8E
    }

    private companion object {
        /** DS:202d: the counts of the system. */
        const val COUNTS = 0x202D
        const val COUNTS_SIZE = 34
        const val LEAVES = 1
        const val NEW_SYSTEM = 2
        const val COMES_ALONG = 0x13
        const val AT_REACH = 0x33
        const val SAFE_ABOVE = 0xFE00
        const val NEAREST = 0x50
        const val CLOUD = 0xBA
        const val OURS_FROM_BEFORE = 0xFE
        const val NO_PERMIT = 9
        const val WRONG_WAY = 0x98AE
        const val FORCED = 0x98AF
        const val WRECKED = 0x98B0
        val OUTCOMES = intArrayOf(2, 2, 2, 2, 2, 2, 2, 2, 2, 2, 2, 3, 3, 4, 5, 6)
        val PERMITS = mapOf(0xA92DC602.toInt() to 13, 0xA925C605.toInt() to 12, 0xA925C682.toInt() to 14)
    }
}
