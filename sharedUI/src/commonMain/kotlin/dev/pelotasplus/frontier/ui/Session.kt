package dev.pelotasplus.frontier.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import dev.pelotasplus.frontier.audio.Card
import dev.pelotasplus.frontier.data.Program
import dev.pelotasplus.frontier.data.SaveFile
import dev.pelotasplus.frontier.draw.Framebuffer
import dev.pelotasplus.frontier.draw.view.Opening as Story
import dev.pelotasplus.frontier.draw.view.Scenery
import dev.pelotasplus.frontier.game.FlightScreen
import dev.pelotasplus.frontier.game.KeptGame
import dev.pelotasplus.frontier.game.Lasting
import dev.pelotasplus.frontier.game.OpeningBoard
import dev.pelotasplus.frontier.game.SoundBox
import dev.pelotasplus.frontier.rules.files.Health
import dev.pelotasplus.frontier.screens.Choice
import dev.pelotasplus.frontier.screens.Hands
import dev.pelotasplus.frontier.screens.Input
import dev.pelotasplus.frontier.screens.Key
import dev.pelotasplus.frontier.screens.Next
import dev.pelotasplus.frontier.screens.Shown
import dev.pelotasplus.frontier.screens.StartScreen

/**
 * One game from the files on: which screen is there, and what the player did since its last pass. It is the page's or the
 * window's, not the composition's: that may be thrown away and made anew in the middle of a flight. It goes on with the [game] that
 * the [keeper] had, if there is a good one.
 */
class Session(
    private val program: Program, store: SaveStore, private val sound: SoundOutput = NoOutput, private val keeper: GameKeeper = NoKeeper, game: ByteArray? = null,
    /** Whether there is a sharp picture here at all. */
    internal val canSharpen: Boolean = canDrawMeshes,
) {
    sealed interface Now
    class Opening internal constructor(internal val screen: StartScreen) : Now
    /** From the [start] 1 to 6 of the first screen, or 0 where it goes on from another run. */
    class Flight internal constructor(val start: Int, internal val screen: FlightScreen) : Now

    private class Down(val scan: Int?)

    private val scenery = Scenery(program)
    private val story = Story(program, scenery)

    val saves = Saves(store) { data -> SaveFile.read(data)?.let(Health(program)::isGood) ?: false }.apply { changed = { (now as? Flight)?.screen?.filesChanged() } }

    /** What goes from one game to the next. */
    private val lasting = Lasting(saves.folder)

    private val box = SoundBox(program)
    private var chosenCard by mutableStateOf(box.card)

    /** What the player hears it with. Each choice asks for the device again. */
    internal var card: Card
        get() = chosenCard
        set(value) {
            chosenCard = value
            box.card = value
            sound.tryAgain()
        }

    /** Which picture the player wants to see; it changes nothing in the game. */
    internal var look by mutableStateOf(Look2D.ORIGINAL)

    internal var choices
        get() = Choices(card, look)
        set(value) {
            if (value.card != card) card = value.card
            look = value.look
        }

    /** How many rows of the window the picture has. */
    internal var rows = 0
    private val sharpRows get() = if (canSharpen && look == Look2D.SHARP && rows > 0) rows.coerceAtLeast(Framebuffer.HEIGHT) else null

    /** Made when it is first asked for. */
    val library by lazy { Library(program) }

    /** Whether the library is before the game. */
    internal var isLibrary by mutableStateOf(false)

    internal fun opensLibrary(isGuide: Boolean) {
        this.isGuide = isGuide
        isLibrary = true
    }

    /** Whether it was asked for because of the page that tells how to play. */
    internal var isGuide = false

    var now: Now by mutableStateOf(game?.let(::goesOn) ?: opening())
        private set
    private val keys = ArrayList<Int>()

    /** A start from a file, chosen before the files are there. */
    private var waiting: Next.Start? = null

    /** What is down, by the key itself: what it writes may change with Shift until it goes up. */
    private val held = HashMap<Any, Down>()

    /** The numbers of what went down since the last pass: it counts for one pass, even when it is up again before that. */
    private val pressed = HashSet<Int>()
    private val clicks = ArrayList<Pair<Int, Int>>()

    /** Whether a thumb pressed what is held since the last pass. */
    private var isNew = false

    /** Where the mouse was last, and whether it moved since the last pass: at rest it leaves the pointer to the keys. */
    private var place: Pair<Int, Int>? = null
    private var isMoved = false

    /** The left button, wherever it is, and whether it went down on the picture. */
    private var isPressed = false
    private var isLeftDown = false
    private var isRightDown = false
    private var across = 0f
    private var down = 0f

    /** What fingers choose, one in each pass, and where one stays down. */
    private val chosen = ArrayDeque<Pair<Int, Int>>()
    private var pressedAt: Pair<Int, Int>? = null

    private val flight get() = (now as? Flight)?.screen

    /** What fingers do with the picture. In the opening a tap is a click. */
    internal val fingers = Fingers(object : Table {
        override fun choiceAt(x: Int, y: Int): Choice? = flight?.choiceAt(x, y)
        override val canTurn get() = flight?.canTurn ?: false
        override val isAnyTap get() = flight?.isAnyTap ?: true
        override fun aimedAt(x: Int, y: Int) = flight?.aimedAt(x, y) ?: (x to y)
        override fun choose(at: Pair<Int, Int>) { chosen.addLast(at) }
        override fun key(code: Int) = tap(code)
        override fun press(at: Pair<Int, Int>?) {
            if (at == null) isLeftDown = false else if (pressedAt == null) click(at) else point(at)
            pressedAt = at
        }

        override fun turn(across: Float, down: Float) = move(across, down)
        override fun turning(isOn: Boolean) = steer(isOn)
    })

    /** What the screen that is there asks of hands without a keyboard. */
    internal val hands: Hands get() = flight?.hands ?: Hands.NONE

    /** Fingers on the buttons beside the picture. */
    internal val grip = Grip(press = { press(it) }, release = { up(it) }, again = ::tap)

    /** Whether these buttons are there. The first finger brings them, and the keyboard or the mouse sends them away. */
    internal var hasPad by mutableStateOf(false)
        private set

    fun touched() { hasPad = true }

    fun untouched() {
        fingers.cancel()
        if (!hasPad) return
        grip.cancel()
        hasPad = false
    }

    val shown: Shown get() = when (val now = now) {
        is Opening -> now.screen.shown
        is Flight -> now.screen.shown
    }
    /** Before a game is chosen. */
    internal val isOpening get() = now is Opening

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

    /** With its first picture, so that nothing else is seen or heard before. */
    private fun goesOn(game: ByteArray): Flight? = KeptGame.read(game)?.let { FlightScreen.resume(program, scenery, it, lasting, box) }?.let {
        it.pass(Input(), TICKS)
        Flight(0, it)
    }

    /** A flight whose time goes on, as of the last pass. */
    internal var isRunning by mutableStateOf(false)
        private set

    internal val canGoBack get() = isLibrary || flight != null

    /** Out of the library, or what the page needs in a game: the end of a name, no to a question, else Escape. */
    internal fun back(): Boolean {
        val flight = flight
        when {
            isLibrary -> isLibrary = false
            flight == null -> return false
            flight.isTyping -> tap(ENTER)
            flight.isAsked -> tap('n'.code)
            else -> tap(Key.ESCAPE)
        }
        return true
    }

    /** The app may be ended now: the flight stays for the next run. */
    fun keep() = keeper.keep(flight?.keep()?.write())

    /** Ends the flight, if there is one. */
    fun startAnew() {
        forgetKeys()
        (now as? Flight)?.screen?.leave()
        now = ended()
        pass()
    }

    private fun ended(): Opening {
        keeper.keep(null)
        return opening()
    }

    /** A key writes [code] and has the number [scan] on the keyboard. The keyboard repeats it while it is held; the game hears of it once. */
    fun down(code: Int?, by: Any = code!!, scan: Int? = null) {
        if (by in held) return
        held[by] = Down(scan)
        if (scan != null) pressed += scan
        if (code != null) keys += code
    }

    /** A thumb goes down on a button. */
    private fun press(key: PadKey) {
        if (key.scan != null) isNew = true
        down(key.code, key, key.scan)
    }

    /** The key for the other picture goes down. Yes: now it is wanted, and not only still held. While something is written it is a letter, and this is not asked. */
    internal fun switches(by: Any): Boolean {
        if (by in held) return false
        held[by] = Down(null)
        return canSharpen
    }

    /** Letters are for a name now, or for the policeman. */
    internal val isWriting get() = flight?.isTyping == true || wanted != null

    /** Whether the game had it. */
    fun up(by: Any): Boolean = held.remove(by) != null

    /** One of the keys that have no name goes up, and what it writes may be another thing now: all of them count as up. */
    fun nameless(): Boolean = held.keys.removeAll { it is Int }

    /** The letter that the policeman at the desk wants, 0 for A; null while nobody asks for one. */
    val wanted: Int? get() = flight?.wanted

    /** An answer without a keyboard. */
    fun letter(n: Int) = tap('a'.code + n)

    /** A key goes down and up again. */
    fun tap(code: Int) { keys += code }

    /** The left button goes down on the picture. */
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
        steer(isRight)
        return isNew
    }

    /** The right button. */
    private fun steer(isOn: Boolean) {
        if (isRightDown == isOn) return
        isRightDown = isOn
        across = 0f
        down = 0f
    }

    /** The window lost the keyboard, and with it what goes up now. */
    fun forgetKeys() {
        fingers.cancel()
        grip.cancel()
        chosen.clear()
        held.clear()
        pressed.clear()
        keys.clear()
        clicks.clear()
        // Not isPressed: a button that is still down is no new click.
        isLeftDown = false
        isRightDown = false
    }

    fun pass() {
        fingers.pass()
        grip.pass(hands)
        step()
        isRunning = flight?.isRunning ?: false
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
            Next.Leave -> ended()
            is Next.Start -> Flight((next.how shr 8) + 1, FlightScreen(program, scenery, next.how, lasting, box))
        }
        // The new screen has its first picture before anything is shown of it.
        pass(Input(place = place))
    }

    private fun pass(input: Input) = when (val now = now) {
        is Opening -> now.screen.also { it.rows = sharpRows }.pass(input, TICKS)
        is Flight -> now.screen.also { it.rows = sharpRows }.pass(input, TICKS)
    }

    private fun input(): Input {
        // For its pass no button is down, so that it is no shot; what was turned meanwhile waits for the next.
        chosen.removeFirstOrNull()?.let { return input(listOf(it), 0 to 0, 0) }
        val motion = across.toInt() to down.toInt()
        // What does not make a whole step waits.
        across -= motion.first
        down -= motion.second
        val buttons = (if (isLeftDown) 1 else 0) + (if (isRightDown) 2 else 0)
        return input(clicks.toList(), motion, buttons).also { clicks.clear() }
    }

    private fun input(clicks: List<Pair<Int, Int>>, motion: Pair<Int, Int>, buttons: Int) =
        Input(keys.toList(), held.values.mapNotNullTo(pressed.toHashSet()) { it.scan }, clicks, motion, buttons, place.takeIf { isMoved }, isNew).also {
            isNew = false
            keys.clear()
            pressed.clear()
            isMoved = false
        }

    private companion object {
        const val TICKS = 2
        const val ENTER = 0x0D
        const val FROM_A_FILE = 0x400

        /** The game's mouse counts two for each point. */
        const val STEPS = 2
    }
}
