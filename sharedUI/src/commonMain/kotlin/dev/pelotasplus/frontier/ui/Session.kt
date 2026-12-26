package dev.pelotasplus.frontier.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import dev.pelotasplus.frontier.audio.Card
import dev.pelotasplus.frontier.data.Program
import dev.pelotasplus.frontier.data.SaveFile
import dev.pelotasplus.frontier.draw.view.Opening as Story
import dev.pelotasplus.frontier.draw.view.Scenery
import dev.pelotasplus.frontier.game.FlightScreen
import dev.pelotasplus.frontier.game.Lasting
import dev.pelotasplus.frontier.game.OpeningBoard
import dev.pelotasplus.frontier.game.SoundBox
import dev.pelotasplus.frontier.rules.files.Health
import dev.pelotasplus.frontier.screens.Input
import dev.pelotasplus.frontier.screens.Next
import dev.pelotasplus.frontier.screens.Shown
import dev.pelotasplus.frontier.screens.StartScreen

/**
 * One game from the files on: which screen is there, and what the player did since its last pass. It is the page's or the
 * window's, not the composition's: that may be thrown away and made anew in the middle of a flight.
 */
class Session(private val program: Program, store: SaveStore, private val sound: SoundOutput = NoOutput) {
    sealed interface Now
    class Opening internal constructor(internal val screen: StartScreen) : Now
    class Flight internal constructor(val start: Int, internal val screen: FlightScreen) : Now

    private class Down(val scan: Int?)

    private val scenery = Scenery(program)
    private val story = Story(program, scenery)

    val saves = Saves(store) { data -> SaveFile.read(data)?.let(Health(program)::isGood) ?: false }.apply { changed = { (now as? Flight)?.screen?.filesChanged() } }

    /** What goes from one game to the next. */
    private val lasting = Lasting(saves.folder)

    private val box = SoundBox(program)
    private var chosen by mutableStateOf(box.card)

    /** What the player hears it with. Each choice asks for the device again. */
    internal var card: Card
        get() = chosen
        set(value) {
            chosen = value
            box.card = value
            sound.tryAgain()
        }

    /** Made when it is first asked for. */
    val library by lazy { Library(program) }

    /** Whether the library is before the game. */
    internal var isLibrary by mutableStateOf(false)

    var now: Now = opening()
        private set
    private val keys = ArrayList<Int>()

    /** A start from a file, chosen before the files are there. */
    private var waiting: Next.Start? = null

    /** What is down, by the key itself: what it writes may change with Shift until it goes up. */
    private val held = HashMap<Any, Down>()

    /** The numbers of what went down since the last pass: it counts for one pass, even when it is up again before that. */
    private val pressed = HashSet<Int>()
    private val clicks = ArrayList<Pair<Int, Int>>()

    /** Where the mouse was last, and whether it moved since the last pass: at rest it leaves the pointer to the keys. */
    private var place: Pair<Int, Int>? = null
    private var isMoved = false

    /** The left button, wherever it is, and whether it went down on the picture. */
    private var isPressed = false
    private var isLeftDown = false
    private var isRightDown = false
    private var across = 0f
    private var down = 0f

    val shown: Shown get() = when (val now = now) {
        is Opening -> now.screen.shown
        is Flight -> now.screen.shown
    }
    val clock: Int get() = when (val now = now) {
        is Opening -> now.screen.clock
        is Flight -> now.screen.game.state.world.clock
    }

    /** A new one each time: nothing of the last run is left. */
    private fun opening(): Opening {
        val board = OpeningBoard(program, lasting)
        val slots = box.plays(board)
        return Opening(StartScreen(program, scenery, story, slots, board.isEndless, board.dice))
    }

    /** Ends the flight, if there is one. */
    fun startAnew() {
        forgetKeys()
        (now as? Flight)?.screen?.leave()
        now = opening()
        pass()
    }

    /** A key writes [code] and has the number [scan] on the keyboard. The keyboard repeats it while it is held; the game hears of it once. */
    fun down(code: Int?, by: Any = code!!, scan: Int? = null) {
        if (by in held) return
        held[by] = Down(scan)
        if (scan != null) pressed += scan
        if (code != null) keys += code
    }

    /** Whether the game had it. */
    fun up(by: Any): Boolean = held.remove(by) != null

    /** One of the keys that have no name goes up, and what it writes may be another thing now: all of them count as up. */
    fun nameless(): Boolean = held.keys.removeAll { it is Int }

    /** The letter that the policeman at the desk wants, 0 for A; null while nobody asks for one. */
    val wanted: Int? get() = (now as? Flight)?.screen?.wanted

    /** An answer without a keyboard. */
    fun letter(n: Int) { keys += 'a'.code + n }

    /** The left button or a finger goes down on the picture. */
    fun click(at: Pair<Int, Int>) {
        clicks += at
        isLeftDown = true
    }

    fun point(at: Pair<Int, Int>) {
        if (at != place) isMoved = true
        place = at
    }

    /** What the mouse went, in points of the picture. It counts while the right button is held. */
    fun move(across: Float, down: Float) {
        if (!isRightDown) return
        this.across += STEPS * across
        this.down += STEPS * down
    }

    /** What is down now. Yes: the left one just went down. */
    fun buttons(isLeft: Boolean, isRight: Boolean): Boolean {
        val isNew = isLeft && !isPressed
        isPressed = isLeft
        if (!isLeft) isLeftDown = false
        if (isRightDown != isRight) {
            isRightDown = isRight
            across = 0f
            down = 0f
        }
        return isNew
    }

    /** The window lost the keyboard, and with it what goes up now. */
    fun forgetKeys() {
        held.clear()
        pressed.clear()
        keys.clear()
        clicks.clear()
        // Not isPressed: a button that is still down is no new click.
        isLeftDown = false
        isRightDown = false
    }

    fun pass() {
        step()
        // Once, also when a new screen had its first pass within this one.
        sound.post(box.pass(TICKS))
    }

    private fun step() {
        var next = pass(input())
        if (next is Next.Start) {
            waiting = next.takeIf { it.how >= FROM_A_FILE && !saves.isLoaded }
            if (waiting != null) return
        } else if (saves.isLoaded) waiting?.let {
            waiting = null
            next = it
        }
        now = when (val next = next) {
            Next.Stay -> return
            Next.Leave -> opening()
            is Next.Start -> Flight((next.how shr 8) + 1, FlightScreen(program, scenery, next.how, lasting, box))
        }
        // The new screen has its first picture before anything is shown of it.
        pass(Input(place = place))
    }

    private fun pass(input: Input) = when (val now = now) {
        is Opening -> now.screen.pass(input, TICKS)
        is Flight -> now.screen.pass(input, TICKS)
    }

    private fun input(): Input {
        val motion = across.toInt() to down.toInt()
        // What does not make a whole step waits.
        across -= motion.first
        down -= motion.second
        val buttons = (if (isLeftDown) 1 else 0) + (if (isRightDown) 2 else 0)
        return Input(keys.toList(), held.values.mapNotNullTo(pressed.toHashSet()) { it.scan }, clicks.toList(), motion, buttons, place.takeIf { isMoved }).also {
            keys.clear()
            pressed.clear()
            clicks.clear()
            isMoved = false
        }
    }

    private companion object {
        const val TICKS = 2
        const val FROM_A_FILE = 0x400

        /** The game's mouse counts two for each point. */
        const val STEPS = 2
    }
}
