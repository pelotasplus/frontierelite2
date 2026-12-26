package dev.pelotasplus.frontier.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.MouseButton
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performMouseInput
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.unit.dp
import dev.pelotasplus.frontier.data.GameFiles
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

/** A career needs no keyboard. */
@OptIn(ExperimentalTestApi::class)
class CareerByClicksTest {
    private lateinit var session: Session
    private val state get() = assertIs<Session.Flight>(session.now).screen.game.state

    private fun ComposeUiTest.pass(times: Int = 1) = repeat(times) { mainClock.advanceTimeBy(48) }

    private fun ComposeUiTest.click(at: Pair<Int, Int>) {
        onNodeWithTag("game").performMouseInput { moveTo(stageIn(640, 480).at(at.first, at.second)); press(MouseButton.Primary); release(MouseButton.Primary) }
        pass(3)
    }

    @Test fun aContractByClicks() = runComposeUiTest {
        mainClock.autoAdvance = false
        session = Session(GameFiles.open(Original.files), MemoryStore())
        setContent { Box(Modifier.requiredSize(640.dp, 480.dp)) { GameScreen(session) {} } }
        pass()
        click(94 to 84)
        state.hold.cabins = 12
        click(TELEPHONE)
        click(THIRD_ROW)
        // The first one here wants to fly somewhere, and the first answer agrees.
        click(FIRST_ROW)
        assertEquals(0, state.status.clients)
        click(FIRST_ROW)
        assertEquals(1, state.status.clients)
        assertTrue(state.hold.passengers in 1..12)
        click(FIRST_ROW)
        // One click for each page; those of the crew and the machines are left out while there are none.
        val pages = List(5) { click(STATUS); state.status.page }
        assertTrue(PASSENGERS in pages, "$pages")
        click(TELEPHONE)
        assertEquals(1, state.status.clients)
    }

    private companion object {
        val TELEPHONE = 56 to 192
        val STATUS = 40 to 192
        val FIRST_ROW = 128 to 19
        val THIRD_ROW = 128 to 89
        const val PASSENGERS = 8
    }
}
