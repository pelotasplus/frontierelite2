package dev.pelotasplus.frontier.game

import dev.pelotasplus.frontier.draw.paint.Canvas
import dev.pelotasplus.frontier.draw.paint.DrawList
import dev.pelotasplus.frontier.draw.view.hide
import dev.pelotasplus.frontier.rules.*
import dev.pelotasplus.frontier.rules.desk.Desk
import dev.pelotasplus.frontier.rules.desk.StatusBook
import dev.pelotasplus.frontier.rules.files.After
import dev.pelotasplus.frontier.rules.travel.TimeControl

/** What is open instead of the view, or over it. */
interface Screens {
    /** A key that opens another page. No: the key is for somebody else. */
    fun opens(key: Int): Boolean

    /** Each pass in which the player may order something: the camera goes, and a [key] may be for the view alone. */
    fun view(key: Int): Boolean = false

    /** A key for the map that is open, 0 for none. No: it is for somebody else. */
    fun key(key: Int): Boolean

    /** What is seen now, as if our ship were in this [state]. */
    fun build(state: Int) {}

    /** The pages of the desk, about ourselves and of the files, once their keys are taken. */
    fun page() {}

    /** What [build] made comes onto the screen. */
    fun paint() {}

    /** After the thinking: what stands over the picture for as long as the radio is open. */
    fun over() {}

    /** Is the camera of the outside view inside something? */
    fun isHidden(): Boolean = false
}

/** The view from the ship and nothing over it. */
internal class ViewAlone(private val rules: Rules) : Screens {
    private val world = rules.state.world
    private val views = rules.scenery.views
    private val canvas = Canvas(rules.scenery.art)
    private var list: DrawList? = null

    override fun opens(key: Int) = false
    override fun key(key: Int) = false
    override fun isHidden() = views.isHidden(world)

    override fun build(state: Int) {
        world.colours.free()
        list = views.build(world, state = state)
    }

    override fun paint() {
        list?.let { views.paint(world, it, canvas) }
        list = null
    }
}

/** How a game ends: after a look at the wreck, in prison, or because the player leaves it. */
enum class End { WRECK, PRISON, LEFT }

/** The parts of one pass, in the order of the original's main loop (main:02bb). The picture is drawn between [react] and [slow]. */
class MainLoop(private val rules: Rules, private val screens: Screens) {
    private val state = rules.state
    private val world = state.world
    private val time = state.time


    /** The key that nobody took: the radio is asked after the thinking. */
    private var left = 0

    /** Why the game is over; null while it goes on. */
    var end: End? = null
        private set

    /** In this pass a saved game was loaded: the rest of the pass is not for it. */
    var isLoaded = false
        private set

    private fun ends(why: End): Boolean {
        if (end == null) end = why
        return true
    }

    private fun isImprisoned() = rules.isOver && ends(End.PRISON)

    /** main:0d89: every thing, from the last one down; a new one of a higher number waits. */
    fun move() {
        state.listOfThings = LIST
        for (n in state.things.indices.reversed()) {
            val thing = state.things[n]
            if (thing.flag and MOVES == 0) continue
            if (thing.restsLeft != 0) {
                thing.restsLeft--
                continue
            }
            thing.restsLeft = thing.rests
            rules.capsule.moved = n
            when (thing.mover) {
                BODY -> rules.laws.moveBody(n)
                OURS -> rules.ourShip.pass(n)
                ANOTHERS -> rules.ships.pass(n)
                A_MACHINE -> rules.mining.moves(n)
            }
        }
    }

    /**
     * What the modules do with the [key], and with the picture besides making it. [draw] makes the view for the state it is told:
     * in a scene as it is before that ends, else after an order was taken. So a jump shows the new system for one pass. The keys of the
     * time, of the files, of the desk and of the pages about ourselves come last. Yes: the game is over.
     */
    fun react(key: Int, isHidden: () -> Boolean = { false }, draw: (state: Int) -> Unit = {}): Boolean {
        val now = world.state
        val isDeaf = state.loop.hasNoKeys
        isLoaded = false
        // While a name is written, or an answer is due, each key is for that.
        val isAsked = rules.filing.isWaiting
        left = if (isAsked) 0 else key
        if (left != 0 && !isDeaf && screens.opens(left)) left = 0
        if (screens.key(left)) left = 0
        state.loop.newPass()
        rules.helm.turretLooks()
        val isGone: Boolean
        if (now in SCENES) {
            draw(now)
            isGone = rules.stages.pass(isHidden)
        } else {
            isGone = rules.stages.pass(isHidden)
            if (!isGone && !isAsked && rules.desk.letter == null) rules.trigger.pass()
            if (!isDeaf && (screens.view(left) || left != 0 && rules.orders.take(left))) left = 0
            draw(now)
        }
        when (rules.filing.pass(if (isAsked) key else left)) {
            After.NOT_TAKEN -> Unit
            After.STAY -> left = 0
            After.LOADED -> {
                rules.goOn()
                isLoaded = true
                return false
            }
            After.ENDED -> return ends(End.LEFT)
        }
        when (state.panel.screen) {
            Desk.MODULE -> {
                rules.desk.key(left)
                left = 0
            }
            StatusBook.MODULE -> if (rules.status.key(left)) left = 0
        }
        screens.page()
        if (state.law.policeOut != 0) rules.police.counts()
        return isGone && ends(End.WRECK) || isImprisoned()
    }

    /** main:04d3: when 0c22eh of the clock have gone by, what does not need every picture. */
    fun slow() {
        val gone = world.clock.toUInt() - time.thoughtAt.toUInt()
        val each = TimeControl.THINKS_EACH.toUInt()
        if (gone < each) return
        // ORIGINAL BUG: after a very long step the division does not fit, and the low half stands for its result.
        val units = (if (gone shr 16 < each) gone / each else gone and 0xFFFFu).toInt()
        time.thoughtAt += units * TimeControl.THINKS_EACH
        rules.ourShip.warning()
        if (state.status.isSettling) rules.careers.settle()
        if (state.law.isPoliceCalled) rules.police.comes()
        state.notes.isInAFight = false
        for (n in state.things.indices.reversed()) {
            val thing = state.things[n]
            if (thing.flag and THINKS == 0) continue
            thing.placedAt = 0
            when (thing.mover) {
                BODY -> rules.berths.stationClock(n, units)
                OURS -> rules.ourShip.slowly(n, units)
                ANOTHERS -> rules.ships.think(n, units)
                A_BASE -> rules.missions.leavesBase(n)
            }
        }
    }

    /**
     * main:1918, right after [slow]: until the things of a view were drawn since the start or a load, those with bit 40h have no place on the
     * screen and show no beam. ORIGINAL BUG: it was to be done in each pass, but that mark is never taken back.
     */
    fun forgetPlaces() {
        if (world.wereThingsDrawn) return
        for (thing in state.things) if (thing.flag and 0x40 != 0) {
            thing.shows = 0
            thing.hide()
        }
    }

    /** main:0550: the radio and the messages go on. Yes: the game is over. */
    fun after(): Boolean {
        val isLeftOut = rules.radio.pass(left)
        left = 0
        if (isLeftOut) rules.messages.put() else if (rules.messages.pass() && rules.days.prison()) return ends(End.PRISON)
        return isImprisoned()
    }

    /** After the picture: the next pass scoops, heats and brakes by this speed. */
    fun showSpeed() = rules.ourShip.showSpeed()

    /** main:0217: the clock goes on by what the timer has gathered. */
    fun tick() {
        world.stamp = (world.stamp + 1 and 0xFF).let { if (it == 0) 1 else it }
        world.step = time.gathered
        time.gathered = 0
        val old = world.day
        var now = state.now + world.step.toUInt().toLong()
        if (now.toULong() >= time.due.toULong()) {
            state.now = time.due
            state.events(Events.TIME_IS_UP, state.ship)
            now = time.due
            time.due = NEVER or (now and 0xFFFFFFFFL)
        }
        state.now = now
        if (world.day != old) {
            if ((old and 0xFFFF) % 7 == 0) state.events(Events.NEW_WEEK, state.ship)
            state.events(Events.NEW_DAY, state.ship)
        }
        time.plainStep = time.plainGathered
        time.plainGathered = 0
        isImprisoned()
    }

    internal companion object {
        private const val LIST = 0x2AC10004
        private const val MOVES = 1
        private const val THINKS = 2
        private const val BODY = 1
        private const val OURS = 3
        private const val A_BASE = 0x0E
        private const val A_MACHINE = 0x11
        private const val NEVER = -0x100000000L

        /** In a jump, and on the ways into and out of a station: there nobody takes orders. */
        val SCENES = setOf(Doing.JUMPING) + (0x18..0x44 step 4)
    }
}
