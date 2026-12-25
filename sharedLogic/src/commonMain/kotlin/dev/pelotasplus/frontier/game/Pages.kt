package dev.pelotasplus.frontier.game

import dev.pelotasplus.frontier.draw.Framebuffer
import dev.pelotasplus.frontier.draw.paint.Canvas
import dev.pelotasplus.frontier.draw.paint.DrawList
import dev.pelotasplus.frontier.draw.view.Look
import dev.pelotasplus.frontier.numbers.s16
import dev.pelotasplus.frontier.rules.*
import dev.pelotasplus.frontier.rules.own.Middle
import dev.pelotasplus.frontier.rules.travel.TimeControl
import dev.pelotasplus.frontier.screens.*

/** The view from our ship with all that lies over it and below it, and the maps in its place. */
internal class Pages(private val rules: Rules) : Screens {
    private val state = rules.state
    private val world = state.world
    private val cockpit = state.cockpit
    private val scenery = rules.scenery
    private val views = scenery.views
    private val write = Writer(state, scenery.art, scenery.font)
    private val panel = Panel(state, write, Scanner(state, scenery.art), rules.reach)
    private val over = Over(state, write)
    private val turner = PageTurner(state)
    private val side = MapSide(state, scenery, write, panel, rules.middle, rules.jumps, turner) { rules.messages.message }
    private val orbits = OrbitMap(side, rules.orbits)
    private val stars = StarMap(side, GalaxyMap(side), SystemPages2D(side, orbits), orbits)
    private val keyboard = Keyboard(state)
    private val pointer = Pointer(state)
    private val canvas = Canvas(scenery.art)

    /** The whole screen without the pointer. What a pass leaves on it is under the next. */
    val on = Framebuffer()
    private var list: DrawList? = null

    /** The button of the pace that is lit. ORIGINAL BUG: on a page that was opened later it is the first, however fast the time goes. */
    private var pace = FIRST_PACE

    private val page: Page? get() = when (state.panel.screen) {
        Middle.MAPS -> stars
        OrbitMap.MODULE -> orbits
        else -> null
    }

    init {
        rules.stages.opensView = ::openView
    }

    // ---------------------------------------------------------------- keys

    override fun opens(key: Int): Boolean {
        when (key) {
            Key.F1 -> if (cockpit.isOpen) nextView() else openView()
            Key.F2 -> {
                stars.open()
                world.drawn = WHOLE
                pace = FIRST_PACE
            }
            // UNTIL STEP 4: the status pages.
            Key.F3 -> Unit
            Key.F4 -> asks()
            // UNTIL STEP 8: the second time the preferences.
            Key.ESCAPE -> {
                rules.timeControl.pause()
                pace = PAUSE
            }
            else -> return false
        }
        return true
    }

    /** el2m03:0d22: ahead, behind, the turrets that the ship has, outside. */
    private fun nextView() {
        world.look = when (world.look) {
            Look.AHEAD -> Look.REAR
            Look.REAR -> if (state.ship.u8(PLACES_FOR_GUNS) <= 2) Look.OUTSIDE else if (s16(world.turretUp) < 0) Look.LEFT else Look.RIGHT
            Look.LEFT, Look.RIGHT -> Look.OUTSIDE
            else -> Look.AHEAD
        }
    }

    /** el2m03:0d60. What turned a map does not turn the ship. */
    private fun openView() {
        turner.to(Middle.VIEW)
        rules.middle.asBefore()
        cockpit.scene = 0xFF
        cockpit.isLive = true
        cockpit.pointer = cockpit.pointerBefore
        world.air = AIR
        world.drawn = WHOLE
        world.titled = true
        pace = FIRST_PACE
    }

    /** UNTIL STEP 4: the desk and the radio, where one asks for the start or for a berth. */
    private fun asks() {
        when (world.state) {
            Doing.BERTHED, Doing.IN_BERTH -> if (rules.orders.mayStart()) rules.events.isOver = true
            in ON_THE_RADIO -> state.things[world.target].let { if (world.target != 0 && it.flag != 0 && it.traits and Trait.STATION != 0) rules.orders.askToDock(it) }
        }
    }

    override fun view(key: Int): Boolean {
        keyboard.camera()
        if (key != Key.OTHER || !cockpit.isOpen) return false
        pointer.aim()
        if (world.state == Doing.AUTOPILOT) world.state = Doing.BY_HAND
        return true
    }

    override fun key(key: Int): Boolean {
        val before = state.panel.screen to state.panel.openMap
        val isTaken = page?.key(key) ?: false
        if (state.panel.screen to state.panel.openMap != before) pace = FIRST_PACE
        val chosen = key - TimeControl.FIRST
        if (isTaken || chosen !in 0..4) return isTaken
        if (world.state == Doing.JUMPING) pace = FIRST_PACE else if (!state.notes.isInAFight) pace = FIRST_PACE + chosen
        return false
    }

    // ------------------------------------------------------------- drawing

    override fun isHidden() = views.isHidden(world)

    override fun build(state: Int) {
        world.colours.free()
        page?.let {
            list = null
            it.draw(on)
            return
        }
        list = views.build(world, state = state)
        if (state == Doing.JUMPING && world.look > Look.REAR) world.look = Look.AHEAD
        if (!world.titled) return on.pixels.fill(0, FLOOR, on.pixels.size)
        panel.again(rules.messages.message.takeIf { this.state.panel.owner == Middle.MESSAGES }, on)
        panel.pass(on)
    }

    override fun paint() {
        list?.let {
            on.pixels.copyInto(canvas.pixels, 0, 0, FLOOR)
            views.paint(world, it, canvas)
            canvas.pixels.copyInto(on.pixels, 0, 0, FLOOR)
            over.draw(on)
        }
        list = null
        if (state.time.pace == TimeWords.NORMAL) pace = FIRST_PACE
        if (world.titled) panel.pace(pace, on)
    }

    /** A copy with the pointer on it. */
    fun withPointer(): ByteArray = Framebuffer(on.pixels.copyOf()).also { write.picture(POINTER, state.devices.x, state.devices.y, it) }.pixels

    /** Where one can click. */
    fun areas(): List<Area> = when {
        !world.titled -> emptyList()
        cockpit.areWeaponsShown -> (page?.areas() ?: side.areas) + panel.arms()
        else -> page?.areas() ?: side.areas
    }

    /** The colours 80h to ffh of a page that has its own. */
    val colours: ByteArray? get() = page?.colours

    private companion object {
        const val POINTER = 0
        const val PAUSE = 0x5D
        const val FIRST_PACE = 0x5F
        const val AIR = 0x030317
        const val WHOLE = 0xFF
        const val FLOOR = Canvas.WIDTH * Canvas.HEIGHT
        const val PLACES_FOR_GUNS = 0xA7
        val ON_THE_RADIO = setOf(Doing.BY_HAND, Doing.AUTOPILOT, Doing.CLEARED, Doing.LIFTING, Doing.BESIDE, Doing.TOUCHED_DOWN, Doing.LANDED, Doing.OUT, Doing.UP)
    }
}
