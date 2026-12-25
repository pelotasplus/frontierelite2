package dev.pelotasplus.frontier.screens

import dev.pelotasplus.frontier.draw.Framebuffer
import dev.pelotasplus.frontier.galaxy.Leftovers
import dev.pelotasplus.frontier.rules.PanelWords
import dev.pelotasplus.frontier.rules.files.FileRow
import dev.pelotasplus.frontier.rules.files.Filing
import dev.pelotasplus.frontier.rules.files.Notice
import dev.pelotasplus.frontier.rules.files.Sort
import dev.pelotasplus.frontier.texts.Argument
import dev.pelotasplus.frontier.texts.Values

/** The preferences and the lists of files on the screen (el2m10). */
class FilePages(private val side: MapSide, private val filing: Filing) : Page {
    private val state = side.state
    private val words = state.files
    private val write = side.write
    private val boxes = readAreas(state.program["el2m10"], BOXES)
    private val saving = readAreas(state.program["el2m10"], OK_BOX)

    /** A message is younger than the needles, and covers their ends. */
    internal var isMessageNewer = false

    override fun open() = Unit
    override fun close() = filing.close()

    /** Its keys are taken at the end of a pass, with those of the time. */
    override fun key(code: Int) = false

    override fun areas(): List<Area> = side.areas + when (words.mode) {
        Filing.PREFERENCES -> boxes
        Filing.SAVE -> rows() + saving
        else -> rows()
    }

    private fun rows() = placed { n, _, x, y -> Area(x, y, x + ACROSS, y + DOWN, Filing.FIRST_ROW + n) }

    /** Thirteen rows to a column. */
    private fun <T> placed(what: (n: Int, row: FileRow, x: Int, y: Int) -> T) =
        filing.rows.mapIndexed { n, row -> what(n, row, LEFT + ACROSS * (n / A_COLUMN), TOP + DOWN * (n % A_COLUMN)) }

    override fun draw(on: Framebuffer, leftovers: Leftovers) {
        side.clear(Filing.AIR, on)
        side.panel.beside(TITLE, on)
        write.picture(OPEN, 0x100, 0xBC, on)
        write.picture(if (filing.isFromStart) STANDS else STANDS_OPEN, 0, 0xB3, on)
        val notice = filing.notice
        when {
            notice != null -> notice(notice, on)
            words.mode == Filing.PREFERENCES -> preferences(on)
            else -> list(on)
        }
        if (filing.isTyping) saving[1].let { box ->
            on.box(box.left, box.right, box.top, box.bottom - 1, 0)
            write.text(state.career.name, box.left + 1, box.top + 1, on, side.ink(PanelWords.SPOKEN))
        }
        side.finish(isMessageNewer, on)
    }

    private fun ink(n: Int, colour: Int) = state.panel.setTextInk(n, side.ink(colour).toByte())
    private fun name(data: ByteArray) = Argument(0, data)
    private fun name(text: String) = name(text.toBytes())
    private fun String.toBytes() = ByteArray(length) { this[it].code.toByte() }

    private fun notice(notice: Notice, on: Framebuffer) {
        if (notice.name == null) return write.text(notice.text, Values(a = notice.error), 0x64, 0x5A, on, side.ink(PanelWords.TITLE))
        ink(1, PanelWords.HEAD)
        write.text(notice.text, Values(d = name(notice.name)), 0x64, 0x46, on, side.ink(if (notice.text == SAVING) PanelWords.WEAPONS else PanelWords.MARK))
    }

    private fun preferences(on: Framebuffer) {
        for ((n, box) in boxes.withIndex()) write.picture(if (filing.switches.isOn(n)) ON else OFF, box.left, box.top, on)
        ink(0x0F, PanelWords.HEAD)
        ink(3, PanelWords.SPOKEN)
        ink(1, PanelWords.PLAIN)
        for (text in SWITCHES) write.text(text, Values(), 6, 9, on, side.ink(PanelWords.PLAIN))
    }

    private fun list(on: Framebuffer) {
        val title = side.ink(PanelWords.TITLE)
        if (words.mode == Filing.SAVE) {
            ink(1, PanelWords.HEAD)
            ink(2, PanelWords.TITLE)
            write.text(SAVE_AS, Values(d = name(state.career.name), e = name(words.ending)), 0x2D, 5, on, title)
        } else write.text(if (words.mode == Filing.LOAD) TO_LOAD else TO_DELETE, Values(), 0x32, 5, on, title)
        ink(1, PanelWords.HEAD)
        write.text(THE_WAY, Values(d = name(words.path)), 0x0A, 0x0F, on, side.ink(PanelWords.HEAD))
        placed { _, row, x, y -> write.text(row.name.toBytes(), x, y, on, side.ink(INKS.getValue(row.sort)), hasShadow = true) }
        if (words.mode == Filing.SAVE) write.picture(OFF, saving[0].left, saving[0].top, on)
    }

    private companion object {
        const val BOXES = 0x938
        const val OK_BOX = 0xB0F
        /** "Preferences", on all of them. */
        const val TITLE = 0x9416
        const val OPEN = 0x64
        const val STANDS = 0x5D
        const val STANDS_OPEN = 0x5E
        const val ON = 0x5B
        const val OFF = 0x5C
        val SWITCHES = 0x9400..0x9401
        const val TO_LOAD = 0x9403
        const val TO_DELETE = 0x9404
        const val SAVE_AS = 0x9405
        const val THE_WAY = 0x9406
        const val SAVING = 0x940A
        const val LEFT = 0x0A
        const val TOP = 0x1E
        const val DOWN = 0x0A
        const val ACROSS = 0x3E
        const val A_COLUMN = 13
        val INKS = mapOf(Sort.FILE to PanelWords.MARK, Sort.FOLDER to PanelWords.TITLE, Sort.PARENT to PanelWords.SPOKEN, Sort.DRIVE to PanelWords.PLAIN)
    }
}
