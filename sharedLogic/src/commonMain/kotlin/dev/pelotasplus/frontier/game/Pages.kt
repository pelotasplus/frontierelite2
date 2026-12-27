package dev.pelotasplus.frontier.game

import dev.pelotasplus.frontier.audio.Effect
import dev.pelotasplus.frontier.draw.Framebuffer
import dev.pelotasplus.frontier.draw.paint.Canvas
import dev.pelotasplus.frontier.draw.paint.DrawList
import dev.pelotasplus.frontier.draw.view.Look
import dev.pelotasplus.frontier.rules.*
import dev.pelotasplus.frontier.rules.desk.Desk
import dev.pelotasplus.frontier.rules.desk.StatusBook
import dev.pelotasplus.frontier.rules.files.Filing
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
    private val turner = rules.turner
    private val side = MapSide(state, scenery, write, panel, rules.middle, rules.jumps, turner) { rules.messages.message }
    private val orbits = OrbitMap(side, rules.orbits)
    private val stars = StarMap(side, GalaxyMap(side), SystemPages2D(side, orbits), orbits)
    private val faces = Faces(state.program)
    private val ship = ShipPicture(side)
    private val desk = DeskPages(side, rules.desk, faces, ship)
    private val status = StatusPages(side, rules.status, rules.reach, rules.machines, ship)
    private val files = FilePages(side, rules.filing)
    private val prison = PrisonPage(side, faces)
    private val radio = RadioLines(state, write, rules.radio) { rules.ports.codes() }
    private val keyboard = Keyboard(state)
    private val pointer = Pointer(state)
    private val canvas = Canvas(scenery.art)

    /** The whole screen without the pointer. What a pass leaves on it is under the next. */
    val on = Framebuffer()
    private var list: DrawList? = null

    /** The button of the pace that is lit. ORIGINAL BUG: on a page that was opened later it is the first, however fast the time goes. */
    private var pace = FIRST_PACE

    /** The message that the last page of [papers] showed. */
    private var message: Said? = null

    private val map: Page? get() = when (state.panel.screen) {
        Middle.MAPS -> stars
        OrbitMap.MODULE -> orbits
        else -> null
    }

    /** Those whose keys come at the end of a pass. */
    private val paper: Page? get() = when (state.panel.screen) {
        Desk.MODULE -> desk
        StatusBook.MODULE -> status
        Filing.MODULE -> files
        else -> null
    }
    private val page get() = map ?: paper

    init {
        rules.stages.opensView = ::openView
        rules.orders.opensView = ::view
        rules.filing.view = ::view
        rules.events.changes = status::again
        rules.status.changed = status::again
    }

    // ---------------------------------------------------------------- keys

    override fun opens(key: Int): Boolean {
        if (key in PAGES) state.sounds.effect(Effect.BUTTON)
        when (key) {
            Key.F1 -> view()
            Key.F2 -> {
                stars.open()
                world.drawn = WHOLE
                pace = FIRST_PACE
            }
            Key.F3 -> status.open()
            Key.F4 -> if (rules.desk.call()) rules.radio.open()
            Key.ESCAPE -> {
                rules.filing.escape()
                pace = PAUSE
            }
            else -> return false
        }
        return true
    }

    private fun view() = if (cockpit.isOpen) rules.helm.nextView() else openView()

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

    override fun view(key: Int): Boolean {
        keyboard.camera()
        if (key != Key.OTHER || !cockpit.isOpen) return false
        pointer.aim()
        if (world.state == Doing.AUTOPILOT) world.state = Doing.BY_HAND
        return true
    }

    override fun key(key: Int): Boolean {
        val before = state.panel.screen to state.panel.openMap
        val isTaken = map?.key(key) ?: false
        if (state.panel.screen to state.panel.openMap != before) pace = FIRST_PACE
        val chosen = key - TimeControl.FIRST
        if (isTaken || chosen !in 0..4) return isTaken
        if (world.state == Doing.JUMPING) pace = FIRST_PACE else if (!state.notes.isInAFight) pace = FIRST_PACE + chosen
        return false
    }

    // ------------------------------------------------------------- drawing

    /** The time stands, as after [Key.ESCAPE], but nothing is heard of it. */
    fun stop() {
        rules.timeControl.pause()
        pace = PAUSE
    }

    override fun isHidden() = views.isHidden(world)

    override fun build(state: Int) {
        world.colours.free()
        map?.let {
            list = null
            it.draw(on)
            return
        }
        if (paper != null) return
        list = views.build(world, state = state)
        if (state == Doing.JUMPING && world.look > Look.REAR) world.look = Look.AHEAD
        if (!world.titled) return on.pixels.fill(0, FLOOR, on.pixels.size)
        panel.again(rules.messages.message, on)
        panel.pass(on)
    }

    override fun page() {
        val open = paper ?: return
        list = null
        val now = rules.messages.message
        // Until the needles are drawn again a new message covers their ends.
        val isNewer = now != null && now !== message
        desk.isMessageNewer = isNewer
        status.isMessageNewer = isNewer
        files.isMessageNewer = isNewer
        message = now
        open.draw(on)
    }

    override fun over() { if (cockpit.isOpen) radio.draw(on) }

    override fun paint() {
        list?.let {
            on.pixels.copyInto(canvas.pixels, 0, 0, FLOOR)
            views.paint(world, it, canvas)
            canvas.pixels.copyInto(on.pixels, 0, 0, FLOOR)
            over.draw(on)
        }
        list = null
        if (state.time.pace == TimeWords.NORMAL) pace = FIRST_PACE
        // The pages of the files have a button of their own there.
        if (world.titled && page !== files) panel.pace(pace, on)
    }

    /** The end of a career, on the whole screen. */
    fun imprisoned() = prison.draw(on)

    /** The colours of that. */
    val prisonColours get() = prison.colours

    /** A copy with the pointer on it. */
    fun withPointer(): ByteArray = Framebuffer(on.pixels.copyOf()).also { write.picture(POINTER, state.devices.x, state.devices.y, it) }.pixels

    /** Where one can click. */
    fun areas(): List<Area> = when {
        !world.titled -> emptyList()
        cockpit.areWeaponsShown -> (page?.areas() ?: side.areas) + panel.arms()
        else -> page?.areas() ?: side.areas
    }

    // ------------------------------------------------------------- fingers

    /** A view or a map is there, which can be turned. */
    val canTurn get() = paper == null

    /** What a finger there means, on the page or the panel; null for a place in a view or on a map, and for nothing. */
    fun choiceAt(x: Int, y: Int): Choice? {
        if (y >= Panel.TOP) return choice(if (canTurn) areas().filter { it.top >= Panel.TOP } else areas(), x, y)
        if (!canTurn) return choice(areas(), x, y) ?: areas().filter { it.top < Panel.TOP }.byItsWords(x, y)?.let { choice(it) }
        if (cockpit.isOpen) return radio.places().nearest(x, y, reach = 0)?.let { Choice(it, it.code, false, x to y, opened()) }
        // The bodies of a system are buttons; on the map of the stars their places are left over.
        return if (map === stars && state.panel.openMap == MapWords.SYSTEM) choice(areas().filter { it.top < Panel.TOP }, x, y) else null
    }

    private fun choice(places: List<Area>, x: Int, y: Int): Choice? {
        val area = places.nearest(x, y) ?: return null
        return choice(area, x)
    }

    private fun choice(area: Area, x: Int = 0): Choice {
        val isBar = map === orbits && area.code == OrbitMap.BAR
        val (across, down) = areas().pointIn(area)
        return Choice(area, null, isBar, (if (isBar) x.coerceIn(area.left, area.right) else across) to down, opened())
    }

    /** Which page is open. The desk's menus have one number: they are known by their headline and by what their rows are about. */
    private fun opened() = with(state) { listOf(panel.screen, panel.openMap, desk.page, status.page, files.mode, desk.first, desk.many, desk.title) } +
        (if (page === desk) rules.desk.rows.all.flatMap { listOf(it.text, it.who) } else emptyList())

    /** What the open page, view or map can be moved with. */
    val hands: Hands get() = when (state.panel.screen) {
        Middle.MAPS -> when (state.panel.openMap) {
            MapWords.STARS -> Hands.STARS
            MapWords.GALAXY -> Hands.GALAXY
            else -> Hands.PAGE
        }
        OrbitMap.MODULE -> Hands.ORBITS
        else -> if (paper != null) Hands.PAGE else if (world.look == Look.OUTSIDE) Hands.OUTSIDE else Hands.FLIGHT
    }

    /** Where a finger's tap into a view or a map goes. */
    fun aimedAt(x: Int, y: Int): Pair<Int, Int> = when {
        y >= Panel.TOP -> x to y
        cockpit.isOpen -> pointer.aimedAt(x, y)
        map === orbits -> orbits.aimedAt(x, y)
        else -> x to y
    }

    /** The colours 80h to ffh of a page that has its own. */
    val colours: ByteArray? get() = page?.colours

    private companion object {
        val PAGES = setOf(Key.F1, Key.F2, Key.F3, Key.F4, Key.ESCAPE)
        const val POINTER = 0
        const val PAUSE = 0x5D
        const val FIRST_PACE = 0x5F
        const val AIR = 0x030317
        const val WHOLE = 0xFF
        const val FLOOR = Canvas.WIDTH * Canvas.HEIGHT
    }
}
