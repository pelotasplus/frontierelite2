package dev.pelotasplus.frontier.rules.files

import dev.pelotasplus.frontier.audio.Effect
import dev.pelotasplus.frontier.data.SaveFile
import dev.pelotasplus.frontier.rules.*
import dev.pelotasplus.frontier.rules.own.Messages
import dev.pelotasplus.frontier.rules.travel.TimeControl

enum class Sort { FILE, FOLDER, PARENT, DRIVE }

/** One row of a list. */
class FileRow(val sort: Sort, val name: String, val size: Int)

/** What a pass of the preferences leads to: the key is for somebody else, nothing else happens, a game was loaded, or the game ends. */
enum class After { NOT_TAKEN, STAY, LOADED, ENDED }

/** What stands on the page alone: a [text], the [name] of a file in it or the number of an [error] of the disk. */
class Notice(val text: Int, val name: ByteArray? = null, val error: Int? = null)

/**
 * The preferences and the files (el2m10). Where the original waits inside a pass, for the letters of a name, an answer or a key after
 * an error, here each pass takes one key. [screen] opens a module, and [view] is the way back to the view from the ship.
 */
class Filing(
    private val state: State, private val disk: Disk, private val health: Health, private val timeControl: TimeControl, private val messages: Messages,
    private val screen: (Int) -> Unit,
) {
    private val words = state.files
    private val code = state.program["el2m10"]
    val switches = Switches(state)
    internal var view: () -> Unit = {}

    /** DS:07fe: 64 rows, and how many are there now. What an older and longer list left stays behind them. */
    private val table = Array(MOST) { FileRow(Sort.FILE, "", 0) }
    private var count = 0
    /** el2m10:0a89: the last error of the disk. */
    private var error = 0
    val rows: List<FileRow> get() = table.take(count)

    /** What it waits for by itself: a letter of the name, an answer, or any key while an error is shown. */
    var isTyping = false
        internal set
    var notice: Notice? = null
        internal set
    val isWaiting get() = isTyping || notice != null

    /** Whether a file is to be deleted: `y` does it, any other key does not. */
    val isAsked get() = notice?.text == DELETING
    private var deleted = ""

    /** ORIGINAL BUG: from the start screen the button of the pause stays on the panel. */
    var isFromStart = false
        internal set
    val isOpen get() = words.mode != 0

    /** For the tests: the list as the memory of the original has it. */
    internal fun load(rows: ByteArray, count: Int, error: Int) {
        for (n in table.indices) {
            val row = Listed(rows, ROW * n)
            table[n] = FileRow(Sort.entries.getOrElse(row.u16(0) / 2) { Sort.DRIVE }, row.text(6).toText(), row.i32(2))
        }
        this.count = count
        this.error = error
    }

    /** el2m10:0bd9, before any game. */
    fun first() {
        words.mode = 0
        words.lastSize = 0
        switches.first()
        timeControl.normal(always = true)
        with(state.law) {
            trust = 0x5555370
            letter = 0
            isBelieved = true
        }
        state.time.sinceStart = 0
        val start = "${disk.drive}:\\" + try { disk.current() } catch (_: DiskError) { words.path.drop(3) }
        val folder = text(FOLDER)
        words.path = (if (start.endsWith('\\')) start else "$start\\") + if (disk.isThere(folder)) "$folder\\" else ""
        words.ending = text(FIRST_ENDING)
        firstName()
        words.largest = SaveFile.LARGEST
    }

    private fun firstName() {
        state.career.name = text(FIRST_NAME).toBytes()
        state.career.shout()
    }

    private fun text(at: Int) = code.untilZero(at).toText()

    /** el2m10:0ba7, from the start screen: the file that was used last ([LAST]), or the list ([THE_LIST]). */
    fun openFrom(code: Int): After {
        words.mode = 0
        firstName()
        timeControl.pause()
        open()
        isFromStart = true
        if (code == LAST && words.lastSize != 0) {
            words.mode = LOAD
            return load(words.lastFile, words.lastSize)
        }
        list(LOAD)
        return After.STAY
    }

    /** el2m10:0d37. */
    private fun open() {
        screen(MODULE)
        words.mode = PREFERENCES
        state.time.set(0, state.time.chosenShift)
        state.world.drawn = 0
        state.world.air = AIR
    }

    /** el2m10:0ded: another screen comes. */
    fun close() {
        words.mode = 0
        isFromStart = false
        isTyping = false
        notice = null
        timeControl.normal(always = true)
        state.world.drawn = 0xFF
        state.world.air = OUTSIDE
    }

    /** el2m10:0e27: the time stops; when it stands already the preferences open, or close. */
    fun escape() {
        if (state.time.isPaused) {
            if (!isOpen) return open()
            view()
        }
        timeControl.pause()
    }

    /** el2m10:0ebc, each pass, with the key that waits or 0. A key for the time closes the page too, and the pace is then the normal one. */
    fun pass(key: Int): After {
        if (isWaiting) return if (key == 0) After.STAY else answer(key)
        val isDeaf = state.loop.hasNoKeys
        if (key == PICTURE && (isOpen || !isDeaf)) return After.STAY
        if (!isDeaf && key in TimeControl.FIRST..TimeControl.FIRST + TimeControl.MOST) {
            val isRefused = state.world.state != Doing.JUMPING && state.notes.isInAFight
            val before = state.said.size
            timeControl.take(key)
            if (isRefused) {
                if (state.said.size > before) state.sounds.effect(Effect.WARNING)
                messages.put()
                return After.STAY
            }
            state.sounds.effect(Effect.BUTTON)
            if (isOpen) view()
            return After.STAY
        }
        return if (isOpen && key != 0) key(key) else After.NOT_TAKEN
    }

    /** el2m10:105c. */
    private fun key(key: Int): After {
        val mode = words.mode
        when {
            key in F7..F9 -> list(LOAD + key - F7)
            key == F10 -> return After.ENDED
            mode == PREFERENCES -> {
                if (!switches.key(key)) return After.NOT_TAKEN
                state.sounds.effect(Effect.BUTTON)
            }
            key in FIRST_ROW..<FIRST_ROW + MOST -> return choose(table[key - FIRST_ROW])
            mode == SAVE && key == ENTER -> save()
            mode == SAVE && key == NAME_KEY -> isTyping = true
            else -> return After.NOT_TAKEN
        }
        return After.STAY
    }

    /** A key for what it waits for. */
    private fun answer(key: Int): After {
        if (isTyping) {
            type(key)
            return After.STAY
        }
        val isMeant = isAsked && key == YES
        notice = null
        if (isMeant) try {
            disk.delete(words.path + deleted)
        } catch (why: DiskError) {
            failed(why.code)
            return After.STAY
        }
        readFolder()
        return After.STAY
    }

    /** main:248f: letters, figures and _, eight of them. */
    private fun type(key: Int) {
        val name = state.career.name
        val isLetter = key in '0'.code..'9'.code || key in 'A'.code..'Z'.code || key in 'a'.code..'z'.code || key == '_'.code
        when {
            key == ENTER -> {
                isTyping = false
                state.career.shout()
            }
            key == BACK -> if (name.isNotEmpty()) state.career.name = name.copyOf(name.size - 1)
            isLetter && name.size < LONGEST -> state.career.name = name + key.toByte()
        }
    }

    // ------------------------------------------------------------- the lists

    private fun list(mode: Int) {
        words.mode = mode
        readFolder()
    }

    /** The folder is another one, by somebody outside: an open list tells of it. */
    fun refresh() { if (words.mode in LOAD..DELETE && notice == null) readFolder() }

    /** el2m10:163d. No sign tells that there are more. */
    private fun add(sort: Sort, name: String, size: Int = 0) {
        if (count < MOST) table[count++] = FileRow(sort, name.take(LETTERS), size)
    }

    /** el2m10:1751: the drives, the folder above, the folders, the files. */
    private fun readFolder() {
        val path = words.path
        count = 0
        for (letter in disk.drives) add(Sort.DRIVE, "$letter:")
        add(Sort.PARENT, text(PARENT_ROW))
        for (folders in listOf(true, false)) try {
            for (entry in disk.find(path, folders)) {
                if (!folders) add(Sort.FILE, entry.name, entry.size)
                else if (entry.isFolder && entry.name != "." && !entry.name.startsWith("..")) add(Sort.FOLDER, "\\" + entry.name)
            }
        } catch (_: DiskError) {
            // The list goes without them.
        }
    }

    /** el2m10:1200. ORIGINAL BUG: a row behind the last one is what an older list left there. */
    private fun choose(row: FileRow): After {
        when (row.sort) {
            Sort.FILE -> when (words.mode) {
                SAVE -> {
                    state.career.name = row.name.substringBefore('.').toBytes()
                    return After.STAY
                }
                DELETE -> {
                    deleted = row.name
                    notice = Notice(DELETING, row.name.toBytes())
                    return After.STAY
                }
                else -> return load(row.name, row.size)
            }
            Sort.FOLDER -> words.down(row.name.drop(1))
            Sort.PARENT -> if (!words.up()) return After.STAY
            Sort.DRIVE -> words.path = row.name + "\\"
        }
        readFolder()
        return After.STAY
    }

    private fun failed(code: Int) {
        error = code
        val text = SAID[code] ?: ANY_ERROR
        notice = Notice(text, error = if (text == ANY_ERROR) code else null)
    }

    /** el2m10:0d8a: for the start screen. */
    private fun keep(name: String, size: Int) {
        words.lastFile = name
        words.lastSize = size
    }

    /**
     * el2m10:124f. The original unpacks over the game that runs; here the file is read and asked first, and only then does the state change. What
     * the original would go wrong with is refused like any other file that is no save.
     */
    private fun load(name: String, size: Int): After {
        if (size !in SaveFile.SMALLEST..SaveFile.LARGEST) return noSave()
        keep(name, size)
        val full = words.path + name
        val data = try {
            disk.open(full)
            try { disk.read(full, size) } finally { disk.close(full) }
        } catch (why: DiskError) {
            failed(why.code)
            return After.STAY
        }
        val save = SaveFile.read(data)?.takeIf(health::isGood) ?: return noSave()
        state.take(save)
        words.countUp()
        state.sounds.endTune()
        return After.LOADED
    }

    /**
     * A game that the app has kept by itself. All that is open in this one closes, for the view opens anew: were it open already, it would turn.
     * No: it is not good, and nothing has changed.
     */
    fun resume(file: ByteArray): Boolean {
        val save = SaveFile.read(file)?.takeIf(health::isGood) ?: return false
        state.take(save)
        words.mode = 0
        state.cockpit.scene = CLOSED
        state.desk.isOpen = false
        state.desk.isRadioOn = false
        state.status.isOpen = false
        state.panel.openMap = 0
        state.orbitMap.open = 0
        return true
    }

    private fun noSave(): After {
        notice = Notice(NOT_A_SAVE)
        return After.STAY
    }

    /** el2m10:12de. A file of that name is never written over. */
    private fun save() {
        for (thing in state.things) if (thing.flag == 0) thing.bytes.fill(0)
        val data = state.toSave().write()
        val name = state.career.name.toText() + words.ending
        keep(name, data.size)
        val full = words.path + name
        try {
            disk.open(full)
            disk.close(full)
            return failed(DiskError.FILE_EXISTS)
        } catch (_: DiskError) {
            // So it should be.
        }
        try {
            disk.create(full)
            try { if (disk.write(full, data) < data.size) throw DiskError(DiskError.FULL) } finally { disk.close(full) }
        } catch (why: DiskError) {
            return failed(why.code)
        }
        readFolder()
        words.countUp()
    }

    /** main:2422: from a loaded file into the game. The tune of the save starts from its beginning. */
    fun goOn() {
        val world = state.world
        state.loop.clear()
        world.step = 0
        with(state.time) {
            gathered = 0
            plainStep = 0
            plainGathered = 0
            due = (0xFFFFFFFFL shl 32) or (due and 0xFFFFFFFFL)
        }
        state.panel.owner = 0
        state.status.next = 0
        world.data.fill(0, WAITING_EVENTS, WAITING_EVENTS + 64)
        state.ourShip = state.things[world.ship]
        world.station = state.things[state.cockpit.portSlot]
        view()
        // Which one plays is asked before it is cut.
        val tune = words.tune
        state.sounds.cutTune()
        state.sounds.endEffects()
        if (tune >= 0) state.sounds.tune(tune)
    }

    private fun ByteArray.toText() = map { (it.toInt() and 0xFF).toChar() }.joinToString("")
    private fun String.toBytes() = ByteArray(length) { this[it].code.toByte() }

    companion object {
        const val MODULE = 0x0A
        /** DS:464a: the pages. */
        const val PREFERENCES = 1
        const val LOAD = 2
        const val SAVE = 3
        const val DELETE = 4
        /** For [openFrom]. */
        const val LAST = 0x504
        const val THE_LIST = 0x404

        private const val CLOSED = 0x7F
        const val NOT_A_SAVE = 0x9415
        const val DELETING = 0x940B
        private const val ANY_ERROR = 0x940C
        /** What is said of the errors of DOS. */
        private val SAID = mapOf(
            0x50 to 0x940E, 0x17 to 0x9410, 0x19 to 0x9410, 0x1A to 0x9410, 0x1B to 0x9410, 0x1F to 0x9410, 0x13 to 0x9411, 2 to 0x9411, 8 to 0x9412, 5 to 0x9413,
            3 to 0x9414, 0x0F to 0x9414, 0x15 to 0x9414,
        )

        private const val FOLDER = 0xA80
        private const val FIRST_NAME = 0xB2D
        private const val FIRST_ENDING = 0xB35
        private const val PARENT_ROW = 0xB3A
        private const val WAITING_EVENTS = 0x596
        const val AIR = 0x0F0F0F
        private const val OUTSIDE = 0x030317
        private const val ROW = 0x14
        const val MOST = 0x40
        private const val LETTERS = 13
        private const val LONGEST = 8
        internal const val FIRST_ROW = 0x80
        private const val F7 = 0xF7
        private const val F9 = 0xF9
        private const val F10 = 0xFA
        private const val ENTER = 0x0D
        private const val BACK = 8
        internal const val NAME_KEY = 0xE0
        private const val YES = 'y'.code
        /** Print Screen. */
        private const val PICTURE = 0xFD
    }
}
