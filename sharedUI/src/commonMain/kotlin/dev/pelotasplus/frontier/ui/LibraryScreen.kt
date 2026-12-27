package dev.pelotasplus.frontier.ui

import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.unit.dp

/** How to play, first of all where it [isGuide]; a look into the game: its pictures, its texts, its stars; and the saves. What is chosen on a page stays while others are looked at. */
@Composable
fun LibraryScreen(library: Library, saves: Saves, onNewGame: (() -> Unit)? = null, isGuide: Boolean = false, isTouch: Boolean = false, onBack: () -> Unit) {
    var isAsking by remember { mutableStateOf(false) }
    var page by remember { mutableIntStateOf(if (isGuide) 0 else 1) }
    val picture = remember { mutableStateOf("0") }
    val words = remember { mutableStateOf("") }
    val text = remember { mutableIntStateOf(library.texts.numbers.first()) }
    val star = remember { mutableStateOf("Sol") }
    val focus = remember { FocusRequester() }
    LaunchedEffect(focus) { focus.requestFocus() }
    Column(
        Modifier.fillMaxSize().safeDrawingPadding().onPreviewKeyEvent { event ->
            (event.key == Key.Tab && !event.isForTheWindow()).also { if (it && event.type == KeyEventType.KeyDown) onBack() }
        }.focusRequester(focus).focusable(),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            TextButton(onBack) { Text("Back to the game") }
            if (onNewGame != null) {
                if (!isAsking) TextButton({ isAsking = true }) { Text("New game") } else {
                    Text("End this game?")
                    TextButton(onNewGame) { Text("Yes") }
                    TextButton({ isAsking = false }) { Text("No") }
                }
            }
        }
        PrimaryTabRow(page) {
            for ((i, name) in listOf(HOW_TO_PLAY, "Pictures", "Texts", "Systems", "Saved games").withIndex()) Tab(page == i, { page = i }, text = { Text(name) })
        }
        Box(Modifier.fillMaxSize().padding(16.dp)) {
            when (page) {
                0 -> GuidePage(isTouch)
                1 -> PicturesPage(library, picture)
                2 -> TextsPage(library, words, text)
                3 -> SystemsPage(library, star)
                else -> SavesPage(saves)
            }
        }
    }
}
