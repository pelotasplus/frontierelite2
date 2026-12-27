package dev.pelotasplus.frontier.game

import dev.pelotasplus.frontier.audio.Silent
import dev.pelotasplus.frontier.audio.Sound
import dev.pelotasplus.frontier.data.Program
import dev.pelotasplus.frontier.data.SaveFile
import dev.pelotasplus.frontier.draw.Framebuffer
import dev.pelotasplus.frontier.draw.Palette
import dev.pelotasplus.frontier.draw.Palettes
import dev.pelotasplus.frontier.draw.paint.Canvas
import dev.pelotasplus.frontier.draw.view.Gravestone
import dev.pelotasplus.frontier.draw.view.Scenery
import dev.pelotasplus.frontier.numbers.stepOf
import dev.pelotasplus.frontier.rules.Cockpit
import dev.pelotasplus.frontier.rules.Doing
import dev.pelotasplus.frontier.rules.TimeWords
import dev.pelotasplus.frontier.rules.travel.TimeControl
import dev.pelotasplus.frontier.screens.Choice
import dev.pelotasplus.frontier.screens.Hands
import dev.pelotasplus.frontier.screens.Input
import dev.pelotasplus.frontier.screens.Key
import dev.pelotasplus.frontier.screens.Keyboard
import dev.pelotasplus.frontier.screens.Next
import dev.pelotasplus.frontier.screens.Pointer
import dev.pelotasplus.frontier.screens.Shown
import dev.pelotasplus.frontier.screens.shown

/**
 * A game as the player sees it, from the first port or a saved game to the stone at its end. [how] is what the choice of the start says, and
 * what is [lasting] comes from the game before and goes to the next.
 */
class FlightScreen(program: Program, private val scenery: Scenery, how: Int, private val lasting: Lasting, sound: Sound = Silent) {
    private lateinit var pages: Pages

    val game = Game(program, scenery, (how shr 8) + 1, lasting, sound) { rules -> Pages(rules).also { pages = it } }
    private val state = game.state
    private val fixed = Palettes(program).fixed
    private val keyboard = Keyboard(state, ::meaning)
    private val pointer = Pointer(state)
    private val clicks = ArrayDeque<Pair<Int, Int>>()

    /** Since when the stone comes nearer; below 0 the game goes on. */
    private var stone = -1

    /** Space went down while a name was written or an answer was due: until it is up again it is no trigger. */
    private var isSpaceTaken = false

    /** The page of the prison is there. */
    private var isInPrison = false

    /** The letter that the policeman at the desk wants, 0 for A; null while nobody asks for one. It is in no manual that the app has. */
    val wanted: Int? get() = game.rules.desk.letter

    /** A name is written, so letters are letters, large and small. */
    val isTyping get() = game.rules.filing.isTyping

    /** How many rows of the window stand for the 200 of the original's screen, for the sharp picture; null for the original's alone. */
    var rows: Int?
        get() = state.world.rows
        set(value) { state.world.rows = value }

    var shown = Shown(pages.on.pixels, palette())
        private set

    /** The last state in which the player could have saved, and how many passes ago that was. */
    private var copy: SaveFile? = null
    private var since = 0

    init {
        state.devices.hasMouse = true
        copy()
    }

    /** One pass; the timer has gone on by [ticks]. */
    fun pass(input: Input, ticks: Int): Next {
        if (stone >= 0) return stone(input, ticks)
        if (isInPrison) return prison(input)
        hear(input)
        // A pause of the browser or the machine is no time of the game.
        val passed = minOf(ticks, MOST_TICKS)
        game.pass(Input(), passed)
        keyboard.tick(passed)
        pointer.tick(passed)
        when (game.end) {
            null -> remember()
            End.LEFT -> return leave()
            End.PRISON -> {
                isInPrison = true
                return prison(Input())
            }
            End.WRECK -> return stone()
        }
        shown = if (state.loop.hasNoPointer) pages.on.shown(palette(), rows != null) else pages.withPointer().shown(palette(), rows != null, hasPointer = true)
        return Next.Stay
    }

    private fun hear(input: Input) {
        isSpaceTaken = Cockpit.SPACE in input.held && (isSpaceTaken || game.rules.filing.isWaiting || wanted != null)
        keyboard.hold(if (isSpaceTaken) input.held - Cockpit.SPACE else input.held, input.isNew)
        input.clicks.forEach { if (clicks.size < MOST_CLICKS) clicks.addLast(it) }
        if (input.buttons and RIGHT != 0) {
            // It steers. The left one is down as well then, but chooses nothing.
            pointer.pass(pages.areas(), input.motion, input.buttons or if (clicks.isEmpty()) 0 else LEFT)
            clicks.clear()
            return keyboard.hear(input)
        }
        input.place?.let(::pointTo)
        val click = clicks.removeFirstOrNull()
        if (click != null) {
            // Up and down between two passes, which the button's state at a pass does not tell.
            pointer.pass(emptyList(), NOWHERE, 0)
            pointTo(click)
            pointer.pass(pages.areas(), NOWHERE, LEFT)
        } else pointer.pass(pages.areas(), NOWHERE, input.buttons)
        keyboard.hear(input)
    }

    // ------------------------------------------------------------- fingers

    /** The game is over but for what is still shown. */
    private val isAtTheEnd get() = stone >= 0 || isInPrison

    /** Its time goes on by itself. */
    val isRunning: Boolean get() = !isInPrison && !state.time.isPaused

    /** Any key goes on, and so does a tap anywhere: in prison, at the stone, and after a message of the files. */
    val isAnyTap: Boolean get() = isAtTheEnd || game.rules.filing.notice != null

    /** A view or a map is there: a finger that moves turns it. */
    val canTurn: Boolean get() = !isAnyTap && pages.canTurn

    /** What a finger there means, on the page, the panel or the radio; null in a view, on a map, and where nothing is. */
    fun choiceAt(x: Int, y: Int): Choice? = if (isAnyTap) null else pages.choiceAt(x, y)

    /** Where a tap goes in a view: to what is nearest to it. */
    fun aimedAt(x: Int, y: Int): Pair<Int, Int> = if (canTurn) pages.aimedAt(x, y) else x to y

    /** A file is to be deleted, and yes or no is waited for. */
    val isAsked: Boolean get() = game.rules.filing.isAsked

    /** What the player's hands need now. Of a ship that is lost nothing can be moved. */
    val hands: Hands get() = when {
        isAtTheEnd || state.world.state == Doing.GONE -> Hands.NONE
        isTyping -> Hands.WRITING
        isAsked -> Hands.ASKED
        wanted != null -> Hands.LETTERS
        else -> pages.hands
    }

    /** For the tests: where the mouse can click. */
    internal fun places() = pages.areas()

    // --------------------------------------------------------------- files

    /** Somebody outside has put a file into the folder. */
    fun filesChanged() = game.rules.filing.refresh()

    private fun copy() {
        since = 0
        copy = if (game.mayBeSaved) state.toCleanSave() else null
    }

    /** Whether a scene begins is known only inside the pass that begins it, so a copy is made each second. */
    private fun remember() {
        if (game.isLoaded) copy() else if (++since >= BETWEEN && game.mayBeSaved) copy()
    }

    /** The game as another run can go on with it: as it is now, or shortly before the scene that is seen. Null: it is over. */
    fun keep(): KeptGame? {
        if (isAtTheEnd || game.isOver || state.world.state == Doing.GONE) return null
        val save = if (game.mayBeSaved) state.toCleanSave() else copy ?: return null
        // Too large for a save, or with an end that none can have.
        val file = try { save.write() } catch (_: IllegalArgumentException) { return null }
        return KeptGame(lasting.of(state), file)
    }

    /** What lasts longer than a game goes to the next. */
    fun leave(): Next {
        lasting.from(state)
        return Next.Leave
    }

    /**
     * Second keys, for what a browser or the machine keeps to itself: 5 is F5, and the brackets are the next slower and faster pace. While
     * the radio is open 5 is its own, and in a name or an answer each key is.
     */
    private fun meaning(typed: Int): Int {
        if (isTyping) return typed
        val key = if (typed in 'A'.code..'Z'.code) typed + 0x20 else typed
        if (game.rules.filing.isWaiting || key == '5'.code && game.rules.radio.isOpen) return key
        val pace = TimeControl.number(state.time.pace)
        return when (key) {
            '5'.code -> Key.F5
            '['.code -> if (pace > 0) TimeControl.FIRST + pace - 1 else key
            ']'.code -> TimeControl.FIRST + minOf(pace + 1, TimeControl.MOST)
            else -> key
        }
    }

    private fun pointTo(place: Pair<Int, Int>) {
        state.devices.x = place.first
        state.devices.y = place.second
    }

    private fun palette(own: ByteArray? = pages.colours): Palette = state.world.colours.palette(fixed).let { made ->
        val flat = own ?: return@let made
        Palette(made.rgb.copyOf().also { flat.copyInto(it, 3 * OF_THE_VIEW) })
    }

    // ------------------------------------------------------------- the end

    /** el2m12:4596. It waits for a key. */
    private fun prison(input: Input): Next {
        if (input.keys.isNotEmpty() || input.clicks.isNotEmpty()) return stone()
        pages.imprisoned()
        shown = pages.on.shown(palette(pages.prisonColours), isSharp = false)
        return Next.Stay
    }

    private val gravestone by lazy { Gravestone(scenery) }
    private val canvas by lazy { Canvas(scenery.art) }

    /** main:0310: the stone begins. */
    private fun stone(): Next {
        state.sounds.endTune()
        stone = 0
        return stone(Input(), ticks = 0)
    }

    /** Any key ends it. */
    private fun stone(input: Input, ticks: Int): Next {
        if (input.keys.isNotEmpty() || input.clicks.isNotEmpty()) return leave()
        stone += stepOf(minOf(ticks, MOST_TICKS), TimeWords.NORMAL)
        if (gravestone.over(stone)) return leave()
        val world = state.world
        world.colours.free()
        world.detail = world.detail.also { it[0] = maxOf(it[0], 0) }
        gravestone.paint(world, state.career.name, stone, canvas, pages.on)
        shown = pages.on.shown(world.colours.palette(fixed), rows != null)
        return Next.Stay
    }

    companion object {
        /** A game that was kept in another run, with its time stopped. Null: it is not good. */
        fun resume(program: Program, scenery: Scenery, kept: KeptGame, lasting: Lasting, sound: Sound = Silent): FlightScreen? {
            var made: FlightScreen? = null
            lasting.from(kept.lasting) {
                // What no save has comes from the start of a new game.
                made = FlightScreen(program, scenery, FIRST_START, lasting, sound).takeIf { it.game.rules.filing.resume(kept.save) }
                made != null
            }
            return made?.apply {
                game.rules.goOn()
                pages.stop()
                copy()
            }
        }

        private const val FIRST_START = 0x001
        /** So many passes between two copies: a second. */
        private const val BETWEEN = 25
        private const val MOST_TICKS = 2
        private const val MOST_CLICKS = 4
        private const val LEFT = 1
        private const val RIGHT = 2
        private val NOWHERE = 0 to 0
        /** From this colour on a page has its own. */
        private const val OF_THE_VIEW = 0x80
    }
}
