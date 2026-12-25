package dev.pelotasplus.frontier

import dev.pelotasplus.frontier.rules.files.Filing
import dev.pelotasplus.frontier.rules.files.Notice
import dev.pelotasplus.frontier.screens.FilePages
import dev.pelotasplus.frontier.screens.Page
import kotlin.test.Test

/** The preferences and the lists of files, against whole pictures of the original. */
class FilePagesTest {
    private fun files(sheets: Sheets): String? {
        val filing = sheets.rules.filing
        val list = sheets.case.bytes("spare")
        fun word(at: Int) = (list[at].toInt() and 0xFF) or (list[at + 1].toInt() and 0xFF shl 8)
        filing.load(list, word(COUNT), word(COUNT + 2))
        val page = FilePages(sheets.side, filing)
        // While a disk is slow the original says what it does; ours never is.
        when (sheets.at) {
            READING -> filing.notice = Notice(0x9408, sheets.state.files.path.encodeToByteArray())
            LOADING -> filing.notice = Notice(0x9409, named(sheets))
            SAVING -> filing.notice = Notice(0x940A, named(sheets))
            ASKING -> filing.notice = Notice(Filing.DELETING, named(sheets))
            SHOWING -> filing.notice = Notice(word(COUNT + 4), error = word(COUNT + 2))
            TYPING -> filing.isTyping = true
            FROM_START -> filing.isFromStart = true
        }
        page.draw(sheets.on, sheets.leftovers)
        // While it waits by itself the places are those of the page before.
        return sheets.wrong(page as Page, hasPlaces = sheets.at == "")
    }

    private fun named(sheets: Sheets) = sheets.case.bytes("named").let { it.copyOf(it.size - 1) }

    @Test fun everyFilePage() = Sheets.check("filepages", 132, ::files)
    @Test fun everyFilePageOfAGame() = Sheets.check("filepages-live", 26, ::files)

    private companion object {
        const val COUNT = 0x500
        const val READING = "el2m10:1782"
        const val LOADING = "el2m10:1898"
        const val SAVING = "el2m10:1931"
        const val ASKING = "el2m10:19f2"
        const val SHOWING = "el2m10:1467"
        const val FROM_START = "el2m10:0d27"
        const val TYPING = "main:24b1"
    }
}
