package dev.pelotasplus.frontier.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

/** A look into the game: its pictures, its texts, its stars. What is chosen on a page stays while others are looked at. */
@Composable
fun LibraryScreen(library: Library) {
    var page by remember { mutableIntStateOf(0) }
    val picture = remember { mutableStateOf("0") }
    val words = remember { mutableStateOf("") }
    val text = remember { mutableIntStateOf(library.texts.numbers.first()) }
    val star = remember { mutableStateOf("Sol") }
    Column(Modifier.fillMaxSize().safeDrawingPadding()) {
        PrimaryTabRow(page) {
            for ((i, name) in listOf("Pictures", "Texts", "Systems").withIndex()) Tab(page == i, { page = i }, text = { Text(name) })
        }
        Box(Modifier.fillMaxSize().padding(16.dp)) {
            when (page) {
                0 -> PicturesPage(library, picture)
                1 -> TextsPage(library, words, text)
                else -> SystemsPage(library, star)
            }
        }
    }
}
