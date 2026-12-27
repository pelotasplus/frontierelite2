package dev.pelotasplus.frontier.screens

import dev.pelotasplus.frontier.audio.Effect
import dev.pelotasplus.frontier.draw.Framebuffer
import dev.pelotasplus.frontier.draw.model.ModelTable
import dev.pelotasplus.frontier.draw.view.Sign
import dev.pelotasplus.frontier.draw.view.World
import dev.pelotasplus.frontier.draw.view.orbits
import dev.pelotasplus.frontier.galaxy.Leftovers
import dev.pelotasplus.frontier.galaxy.Orbits
import dev.pelotasplus.frontier.galaxy.SpaceObject
import dev.pelotasplus.frontier.numbers.Moment
import dev.pelotasplus.frontier.numbers.Num
import dev.pelotasplus.frontier.numbers.s16
import dev.pelotasplus.frontier.rules.*
import dev.pelotasplus.frontier.rules.flight.Laws
import dev.pelotasplus.frontier.texts.Values
import kotlin.math.abs

/** A system from outside: its bodies, their ways, the ships among them and their names, at any time (el2m05). */
class OrbitMap(private val side: MapSide, private val orbits: Orbits) : Page {
    private val state = side.state
    private val map = state.orbitMap
    private val travel = state.travel
    private val cockpit = state.cockpit
    private val code = state.program["el2m05"]

    /** The same game with other things: a copy of ours, or a system made for the map. */
    private val copy = State(
        state.program, World(state.world.data, Array(state.things.size) { SpaceObject(ByteArray(SpaceObject.SIZE), it, 0) }, state.world.colours),
    )
    private val laws = Laws(copy)
    internal val things get() = copy.things
    private val places = side.areas + readAreas(code, AREAS)

    /** ORIGINAL BUG: that the switches are shown outlives the map. Opened again it has its usual buttons, while the keys are still those of the switches. */
    internal var isFresh = false

    init {
        side.turner.whenClosed(MODULE, ::close)
    }

    // --------------------------------------------------------------- opening

    override fun open() = openHere()

    /** el2m05:017f: the system we are in. */
    internal fun openHere() {
        copyThings()
        map.isHere = true
        map.middle = travel.orbitMapBody
        begin()
        map.awayBits = travel.orbitMapAway
        state.world.air = OUR_AIR
        middleIsThere()
    }

    /** el2m05:0340: the system that is chosen on the star map. */
    internal fun openThere() {
        val now = Moment(state.world.day, state.world.clock)
        for (thing in things) thing.flag = 0
        for (body in orbits.objects(side.jumps.system(), now, (things.size - 1 downTo 1).toList())) {
            val thing = things[body.slot]
            body.bytes.copyInto(thing.bytes)
            thing.flag = body.flag
        }
        map.isHere = false
        map.middle = LAST
        begin()
        state.world.air = OTHER_AIR
        middleIsThere()
    }

    /** el2m05:01da. */
    private fun begin() {
        side.turner.to(MODULE)
        map.isTargeting = false
        map.away = FAR
        map.time = state.now
        cockpit.pointer = intArrayOf(0x100, 0x100)
        map.open = 0xFFFF
        isFresh = true
    }

    /** el2m05:014c: middle and distance are kept for our own system alone. */
    override fun close() {
        map.open = 0
        if (!map.isHere) return
        travel.orbitMapBody = map.middle
        travel.orbitMapAway = map.awayBits
    }

    /** el2m05:0222 and 02ed: what of our surroundings the map keeps. Ships move there by the pull of the bodies alone. */
    private fun copyThings() {
        for ((n, from) in state.things.withIndex()) {
            val thing = things[n]
            from.bytes.copyInto(thing.bytes)
            thing.flag = from.flag
        }
        for (thing in things) if (thing.flag != 0) when (thing.mover) {
            A_BODY -> {}
            PLAYER -> if (thing.order != Order.DOCKED) falls(thing)
            ANOTHERS -> when {
                thing.order == Order.DOCKED || thing.order == Order.JUMP -> copy.remove(thing)
                thing.model == CLOUD -> if (thing.door != 1) copy.remove(thing)
                else -> falls(thing)
            }
            else -> copy.remove(thing)
        }
    }

    private fun falls(thing: SpaceObject) {
        thing.mover = FALLING
        thing.turning = 0
    }

    /** el2m05:019d: a body that is not there gives way to the number below it, one step each time. Below 0 there is none; the original goes on at 255. */
    private fun middleIsThere() {
        if (map.middle > 0 && things[map.middle].flag and 8 == 0) map.middle--
    }

    // ------------------------------------------------------------------ keys

    override fun key(code: Int): Boolean {
        if (code == 0) return true
        val isChoosing = map.isChoosing
        when (code) {
            SWITCH -> {
                if (!isChoosing) {
                    map.isChoosing = true
                    isFresh = false
                    return true
                }
                map.hasNoOrbits = !map.hasNoOrbits
            }
            AIM -> if (isChoosing) map.hasNoNames = !map.hasNoNames else if (map.isHere) {
                map.isTargeting = true
                state.say(0x8A01)
            }
            Key.OTHER -> {
                cockpit.isTargetNew = false
                pick()
                map.isTargeting = false
                val least = nearest()
                if (map.away.exponent < least) map.away = Num(map.away.mantissa, least)
            }
            StarMap.NEARER -> {
                if (state.devices.clickBefore == code && state.devices.sinceClickBefore < TWICE) map.away = Num(0x4000, nearest())
                val away = state.numbers.norm(state.numbers.mul(map.away, LESS))
                if (away.exponent >= nearest()) map.away = away
            }
            StarMap.FARTHER -> map.away = state.numbers.norm(state.numbers.mul(map.away, MORE)).takeIf { it.exponent <= FARTHEST.exponent } ?: FARTHEST
            BAR -> {
                slid()?.let(::timeGoes)
                return true
            }
            Key.LEFT, Key.RIGHT -> {
                val step = (state.time.plainStep shl 13).toUInt().toLong()
                // ORIGINAL BUG: when no time went by, the way back is a whole day.
                timeGoes(if (code == Key.RIGHT) step else (-step and 0xFFFFFFFF) - (1L shl 32))
                return true
            }
            else -> return false
        }
        if (map.isChoosing) {
            map.isChoosing = false
            middleIsThere()
        }
        isFresh = false
        return true
    }

    /** el2m05:0826: the exponent of the least distance from the middle. A place where nothing ever was has no size. */
    private fun nearest(): Int {
        val model = things[map.middle].model
        if (!state.shapes.has(ModelTable.GAME, model)) return 0x0A
        return state.shapes[ModelTable.GAME, model].let { s16(it.headWord(0x0A) + it.headWord(0x0C) + 0x0A) }
    }

    /** el2m05:07a9. */
    private fun pick() {
        val devices = state.devices
        for (thing in onTheScreen(things)) {
            if (abs(s16(thing.screenX - devices.clickX)) + abs(s16(thing.screenY - devices.clickY)) and 0xFFFF > NEAR) continue
            if (map.isTargeting) {
                cockpit.isTargetNew = true
                state.world.target = thing.number
                state.sounds.effect(Effect.TARGET)
                if (state.world.state == Doing.AUTOPILOT) {
                    state.ship.order = Order.START
                    state.ship.goalInTheEnd = thing.number
                }
                return
            }
            if (thing.traits and Trait.ON_THE_GROUND == 0 && thing.mover == A_BODY) {
                cockpit.isTargetNew = true
                map.middle = thing.number
                return
            }
        }
    }

    /** Where a finger's click hits a thing of this map. */
    internal fun aimedAt(x: Int, y: Int) = onTheScreen(things).filter { map.isTargeting || it.traits and Trait.ON_THE_GROUND == 0 && it.mover == A_BODY }.nearest(x, y)

    /** What the bar at the bottom adds to the time: the square of the way from its middle for our own system, the fourth power for any other. */
    private fun slid(): Long? {
        val x = state.devices.x - BAR_LEFT
        if (state.devices.y !in BAR_TOP..BAR_BOTTOM || x !in 0..BAR_WIDE) return null
        val way = x - BAR_WIDE / 2
        val square = way * way
        val size = (if (map.isHere) square else s16(square) * s16(square)).let { if (way < 0) -it else it }
        // ORIGINAL BUG: the upper half of the number stands in its fraction too.
        val high = size ushr 16
        return (s16(high).toLong() shl 32 or (size and 0xFFFF).toLong().shl(16) or high.toLong()) shl 2
    }

    /** el2m05:09b9: everything moves to another time. Clouds stand still. */
    private fun timeGoes(by: Long) {
        map.time += by
        val time = map.time
        val moment = Moment((time shr 32).toInt(), time.toInt())
        for (thing in things.reversed()) {
            if (thing.flag == 0) continue
            thing.restsLeft = 0
            if (thing.mover == A_BODY) orbits.move(thing, moment)
            if (thing.mover != FALLING) continue
            val gone = time - thing.time
            thing.time = time
            if (thing.order == Order.DOCKED) continue
            thing.rests = 0
            laws.gravity(thing, gone.toInt())
            laws.changeParent(thing)
            laws.move(thing, gone)
        }
        state.world.lightDue = 0
    }

    // --------------------------------------------------------------- drawing

    override fun draw(on: Framebuffer, leftovers: Leftovers) {
        side.frame(0x0A, on)
        side.middle(false, on)
        side.write.picture(0x56, 0x100, 0xB2, on)
        if (map.isHere) side.write.picture(0x57, 0x130, Panel.BUTTONS, on)
        if (map.isChoosing && !isFresh) {
            side.write.picture(0x58, 0x100, Panel.BUTTONS, on)
            if (map.hasNoOrbits) side.write.picture(0x59, 0x120, Panel.BUTTONS, on)
            if (map.hasNoNames) side.write.picture(0x5A, 0x130, Panel.BUTTONS, on)
        }
        side.panel.pass(on)
        view(on, leftovers)
    }

    /** The picture above the panel. */
    internal fun view(on: Framebuffer, leftovers: Leftovers) {
        copy.world.rows = state.world.rows
        side.show(side.scenery.views.orbits(copy.world, eye(), leftovers, !map.hasNoOrbits, ::sign), on)
        words(on)
    }

    /** el2m05:0687: a camera on the line from the body in the middle, turned by the pointer. */
    private fun eye(): SpaceObject {
        val eye = SpaceObject(state.world.data.copyOfRange(EYE, EYE + SpaceObject.SIZE), 0, 0)
        val (up, across) = cockpit.pointer
        val axes = state.numbers.spun(across shl 6 and 0xFFFF, -(up shl 6) and 0xFFFF)
        eye.put16s(0, axes)
        val shift = map.away.exponent - 0x1F
        eye.putPlaces(0x2C, LongArray(3) {
            val v = (axes[3 * it + 2] * s16(-map.away.mantissa)).toLong()
            if (shift > 0) v shl minOf(shift, 63) else v shr minOf(-shift, 63)
        })
        eye.placedAt = 0
        return eye
    }

    private fun sign(thing: SpaceObject): Sign = when {
        thing.model == CLOUD -> Sign(CROSS, 1)
        thing.owner == OURS -> Sign(CROSS, 0)
        else -> {
            val mass = if (state.isShip(thing.model)) state.mass(thing.model) else HEAVY + 1
            Sign(DOT, if (mass > HEAVY) 7 else code.u8(SIZES + (mass shr 4)))
        }
    }

    /** el2m05:0376 and 03b0: the time, and the names; the box about the target blinks. */
    private fun words(on: Framebuffer) {
        val mark = side.ink(PanelWords.MARK)
        val time = map.time
        val text = state.texts.fill(code.untilZero(TIME + code.u16(TIME)), Values(time.toInt(), (time shr 32).toInt()))
        side.write.text(text, 0x0A, 0x9E, on, mark)
        if (map.hasNoNames) return
        for (thing in onTheScreen(things)) {
            val x = s16(thing.screenX + 3)
            val y = s16(thing.screenY - 4)
            if (thing.number == state.world.target && state.world.clock and 0x100 == 0) side.write.text(code.untilZero(BOX), x - 8, y, on, mark)
            if (thing.mover != A_BODY) continue
            if (thing.parent != 0) {
                val near = things[thing.parent]
                if (abs(s16(near.screenX - x)) + abs(s16(near.screenY - y)) and 0xFFFF < 10) continue
            }
            side.write.text(thing.name, x, y, on, side.ink(PanelWords.HEAD), hasShadow = true)
        }
    }

    override fun areas() = places

    companion object {
        const val MODULE = 5
        private const val SWITCH = 0xF9
        private const val AIM = 0xFA
        internal const val BAR = 0x80
        private const val BAR_LEFT = 0x106
        private const val BAR_WIDE = 0x3A
        private const val BAR_TOP = 0xB2
        private const val BAR_BOTTOM = 0xBC
        /** So many ticks between two clicks are one double click. */
        private const val TWICE = 0x14
        private const val NEAR = 8
        private const val PLAYER = 3
        private const val FALLING = 5
        private const val LAST = 0x72
        private const val CLOUD = 0xBA
        private const val DOT = 0xB4
        private const val CROSS = 0xB6
        private const val OURS = 0xFF
        private const val HEAVY = 0x12C
        /** In the data segment, and in el2m05. */
        private const val EYE = 0x219F
        private const val TIME = 0xA3
        private const val AREAS = 0xEB
        private const val BOX = 0xF7
        private const val SIZES = 0xF9
        private val FAR = Num(0x7FFF, 0x33)
        private val FARTHEST = Num(0x7FFF, 0x3F)
        private val LESS = Num(0x7998, 0)
        private val MORE = Num(0x435D, 1)
        private const val OUR_AIR = 0x030F03
        private const val OTHER_AIR = 0x0F0303
    }
}
