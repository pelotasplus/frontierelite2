package dev.pelotasplus.frontier.rules.desk

import dev.pelotasplus.frontier.audio.Effect
import dev.pelotasplus.frontier.numbers.s16
import dev.pelotasplus.frontier.rules.Doing
import dev.pelotasplus.frontier.rules.Question

/**
 * The desk of a port (el2m12): a page of rows, and what choosing one leads to. [talks] are found by the text of the row; one that is
 * not there says nothing. [says] lets the last messages go when the desk closes; yes: the game is over. [screen] opens a module.
 */
class Desk(private val counter: Counter, private val talks: Map<Int, Talk>, private val says: () -> Boolean, private val screen: (Int) -> Unit) {
    private val state = counter.state
    private val words = counter.words
    val rows = counter.rows
    val isOpen get() = words.isOpen
    var isOver by counter::isOver

    /** The letter that the policeman waits for, 0 for A; null while nobody asks. */
    val letter: Int? get() = if (isOpen && isAsking && state.law.letter != 0) state.law.letter - 'A'.code else null
    private val isAsking get() = rows.count == 1 && rows[0].text == THE_QUESTION

    /** el2m12:0ab3. Once the time of the question has come a policeman sits there. */
    fun open() {
        words.isAnswered = false
        screen(MODULE)
        words.isOpen = true
        rows.clear()
        words.isLoadNew = false
        val isDue = state.world.stageLeft >= 0
        counter.show(counter.seed(16), if (isDue) POLICEMAN else CLERK, TITLE)
        if (isDue) {
            state.loop.hasNoKeys = true
            val asked = state.law.question ?: Question(0, 0, 0)
            rows.add(THE_QUESTION, asked.page, asked.line, asked.word, who = counter.pointer(counter.here))
        } else {
            for (text in intArrayOf(LAUNCH, SHIPYARD, BOARD, STOCK_MARKET)) rows.add(text)
            counter.tell(WHICH_SERVICE)
        }
        words.page = SERVICES
    }

    /** el2m12:0c14: in a berth or on the ground of a port the desk; elsewhere yes: the radio is wanted. */
    fun call(): Boolean {
        state.devices.refusal = 0
        val isInPort = state.world.state == Doing.BERTHED || state.world.state == Doing.IN_BERTH
        if (isInPort) open()
        return !isInPort
    }

    /** el2m12:0bb4: another screen comes. */
    fun close() {
        words.isOpen = false
        if (says()) isOver = true
        if (words.isLoadNew) state.events(LOAD_CHANGED, state.ship)
    }

    /**
     * el2m12:0fdd: a key while the desk is open, 0 for none; each pass. [word] is what DS:07d8 holds. ORIGINAL BUG: the keys 1 to 4 do not
     * write it, and what moved last chooses the word of a row. In the app it is always the first. No: the key is for somebody else.
     */
    fun key(code: Int, word: Int = FIRST_WORD): Boolean {
        val isTaken = take(code, word)
        // What only turns the page or goes back takes no time.
        if (isOver || code in TURNS && !words.isAnswered) return isTaken || isOver
        if (words.page == A_SHIP) {
            words.shipAcross += state.time.plainStep ushr 3
            words.shipUp += state.time.plainStep ushr 4
        } else words.faceIn = (words.faceIn - state.world.step.toUInt().toLong()).coerceAtLeast(0).toInt()
        return isTaken
    }

    private fun take(code: Int, word: Int): Boolean {
        if (words.isAnswered) return closes()
        val letter = if (code in 'a'.code..'z'.code) code - 0x20 else code
        when {
            // ORIGINAL BUG: the letter waits from every landing on, so A to Z are for the policeman when he does not ask, too.
            state.law.letter != 0 && letter in 'A'.code..'Z'.code -> {
                judge(letter == state.law.letter)
                return closes()
            }
            code == BACK -> back()
            code == UP -> turn(-1)
            code == DOWN -> turn(1)
            code in '1'.code..'4'.code -> press(code - '1'.code, word)
            words.page != SERVICES && code in FIRST_ROW..LAST_ROW -> press(code and 0x0F, code)
            else -> return code == 0
        }
        return true
    }

    /** A wrong letter costs as much trust as two right ones bring back. */
    private fun judge(isRight: Boolean) {
        state.world.stageLeft = -1
        state.loop.hasNoKeys = false
        state.law.letter = 0
        words.isAnswered = true
        val trust = state.law.trust
        state.law.trust = if (isRight) minOf((trust shl 2).toUInt(), MOST_TRUST).toInt() else trust ushr 4
        state.time.sinceStart = 0
    }

    /** The page closes and opens anew: its own key waits for the next pass. */
    private fun closes(): Boolean {
        state.loop.waitingKey = OPENS
        state.devices.refusal = 1
        return true
    }

    private fun press(n: Int, word: Int) {
        val row = s16(n + words.first)
        if (row < words.many) choose(row, word, 0)
    }

    /** el2m12:1427: a row is chosen. [held] grows while the button stays down. */
    fun choose(n: Int, word: Int = FIRST_WORD, held: Int = 0) {
        state.normalSpeed()
        state.sounds.effect(Effect.BUTTON)
        words.held = held
        // ORIGINAL BUG: a row that shows the market of another place, by radio, leads the original anywhere in its memory.
        val row = if (n in 0..<rows.count) rows[n] else return
        talks[row.text]?.chosen(row, word and SECOND_WORD != 0, n)
    }

    /** el2m12:1496: "Go Back...". */
    fun back() {
        val text = when (words.page) {
            UPGRADES, SHIPS, REPAIRS -> SHIPYARD
            A_SHIP -> OTHER_SHIPS
            else -> return
        }
        talks[text]?.chosen(Row(text, 0, 0, 0, 0, 0, 0), false, 0)
    }

    /** el2m12:10de: one row on or back. */
    fun turn(way: Int) {
        val first = s16(words.first + way)
        if (first !in 0..s16(words.many - ON_A_PAGE[words.page / 2])) return
        words.first = first
        if (words.page == ADVERTS) words.firstAdvert = first
    }

    /** Event 5: the board begins at its first advertisement. */
    fun arrives() { words.firstAdvert = 0 }

    /** Event 0fh, in a berth: the same, and the open page is of the new day. */
    fun newNight() {
        words.firstAdvert = 0
        changes()
    }

    /** Event 19h. */
    fun changes() { if (isOpen) again() }

    /** el2m12:08db: a page that is open when its numbers change is made afresh. */
    fun again() {
        val text = when (words.page) {
            A_SHIP -> A_SHIP
            MARKET -> MARKET
            SHIPS -> OTHER_SHIPS
            ADVERTS -> BOARD
            OFFERS -> MISSIONS
            else -> return
        }
        talks[text]?.chosen(if (text == A_SHIP) rows[0] else Row(text, 0, 0, 0, 0, 0, 0), true, 0)
    }

    companion object {
        const val MODULE = 0x0C

        // DS:4b39: the pages, and how many rows of each are seen.
        const val SERVICES = 0
        const val ANSWERS = 2
        const val ADVERTS = 4
        const val MARKET = 6
        const val UPGRADES = 8
        const val SHIPS = 0x0A
        const val A_SHIP = 0x0C
        const val OFFERS = 0x0E
        const val REPAIRS = 0x10
        private val ON_A_PAGE = intArrayOf(4, 14, 4, 14, 14, 14, 14, 4, 0)

        const val FIRST_WORD = 0
        const val SECOND_WORD = 0x10
        private const val BACK = 3
        private const val UP = 5
        private const val DOWN = 6
        private val TURNS = setOf(BACK, UP, DOWN)
        private const val FIRST_ROW = 0x80
        private const val LAST_ROW = 0x9F
        private const val OPENS = 0xF4
        private const val LOAD_CHANGED = 0x12
        private const val MOST_TRUST = 0x15554DC0u
        private const val POLICEMAN = 0x3A
        private const val CLERK = 0x1C

        const val SHIPYARD = 0x980A
        const val BOARD = 0x980B
        const val STOCK_MARKET = 0x980C
        const val OTHER_SHIPS = 0x980F
        const val LAUNCH = 0x9818
        private const val MISSIONS = 0x985F
        private const val THE_QUESTION = 0x986C
        private const val TITLE = 0x98BB
        const val WHICH_SERVICE = 0x98C5
    }
}
