package dev.pelotasplus.frontier

import dev.pelotasplus.frontier.draw.paint.Canvas
import dev.pelotasplus.frontier.draw.view.Look
import dev.pelotasplus.frontier.rules.desk.Desk
import dev.pelotasplus.frontier.screens.*
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** What the desk of a port, the police and the radio show, against whole pictures of the original. */
class DeskPagesTest {
    private val faces = Faces(Original.program)

    private fun desk(sheets: Sheets): String? {
        val page = DeskPages(sheets.side, sheets.rules.desk, faces, ShipPicture(sheets.side))
        val words = sheets.state.desk
        // The memory of a page with a ship is from before the ship turned on.
        if (sheets.at == IN_VIEW && words.page == Desk.A_SHIP) {
            words.shipAcross += sheets.state.time.plainStep ushr 3
            words.shipUp += sheets.state.time.plainStep ushr 4
        }
        page.isMessageNewer = sheets.at == "said"
        page.draw(sheets.on, sheets.leftovers)
        return sheets.wrong(page)
    }

    @Test fun everyDeskPage() = Sheets.check("deskpages", 278, ::desk)
    @Test fun everyDeskPageOfAFlight() = Sheets.check("deskpages-live", 27, ::desk)
    @Test fun everyTalk() = Sheets.check("talk", 432, ::desk)
    @Test fun everyOddPage() = Sheets.check("odd", 51, ::desk)

    /** Without the places to click: those that are left there are of the page before. */
    @Test fun prison() = Sheets.check("prison", 6) { sheets ->
        val page = PrisonPage(sheets.side, faces)
        page.draw(sheets.on)
        sheets.wrong(page, hasPlaces = false)
    }

    /** The view with what is said by radio over it. A row that is chosen is answered in the same picture. */
    @Test fun everyRadioLine() = Sheets.check("radio", 210) { sheets ->
        val state = sheets.state
        val world = state.world
        val tools = sheets.charts.instruments
        val radio = sheets.rules.radio
        fun message() = sheets.rules.messages.message?.takeIf { sheets.charts.isMessageShown }
        val on = sheets.on
        tools.panel.again(message()?.let { sheets.charts.whole(it) }, on)
        val list = Recorded.views.build(world, sheets.leftovers)
        if (world.look > Look.OUTSIDE) world.look = Look.AHEAD
        tools.panel.pass(on)
        val canvas = Canvas(Passes.art, on.pixels.copyOf(Canvas.WIDTH * Canvas.HEIGHT))
        Recorded.views.paint(world, list, canvas)
        canvas.pixels.copyInto(on.pixels)
        tools.over.draw(on)
        state.said.clear()
        radio.pass(state.loop.waitingKey)
        val isAnswered = state.said.isNotEmpty()
        sheets.rules.messages.put()
        if (isAnswered) message()?.let { tools.panel.message(it, on) }
        RadioLines(state, tools.write, radio, sheets.rules.ports::codes).draw(on)
        sheets.wrong(null)
    }

    /** A person of any seed has the colours of a piece for each part, and is drawn inside the box. */
    @Test fun everyFaceIsWhole() {
        for (n in 0..<4096) {
            val seed = n * 0x9E3779B9.toInt()
            assertEquals(384, faces.colours(seed, n % 64).size)
        }
        assertTrue(faces.colours(1, 0).contentEquals(faces.colours(1, 0)))
    }

    private companion object {
        const val IN_VIEW = "main:02d5"
    }
}
