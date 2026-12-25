package dev.pelotasplus.frontier.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableIntState
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

private fun hex(number: Int) = number.toString(16).padStart(4, '0')

/** Every text by its number, and the chosen one in the game's own letters. */
@Composable
fun TextsPage(library: Library, words: MutableState<String>, chosen: MutableIntState) {
    var search by words
    var number by chosen
    val lines = remember { library.texts.numbers.map { it to library.line(it) } }
    val found = remember(search) {
        val wanted = search.trim()
        lines.filter { (number, line) -> hex(number).contains(wanted, ignoreCase = true) || line.contains(wanted, ignoreCase = true) }
    }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        OutlinedTextField(search, { search = it }, Modifier.fillMaxWidth().testTag("search"), label = { Text("Search ${lines.size} texts") }, singleLine = true)
        LazyColumn(Modifier.weight(1f).fillMaxWidth()) {
            if (found.isEmpty()) item { Text("No text holds this.") }
            items(found, { it.first }) { (one, line) ->
                val colour = if (one == number) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent
                Row(Modifier.fillMaxWidth().background(colour).clickable { number = one }.padding(8.dp, 4.dp), Arrangement.spacedBy(12.dp)) {
                    Text(hex(one), color = MaterialTheme.colorScheme.primary)
                    Text(line, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
        val screen = remember(number) { library.drawText(number) }
        val rows = remember(screen) { (screen.pixels.indexOfLast { it.toInt() != 0 } / 320 + 6).coerceIn(30, 200) }
        val argb = remember(screen) { IntArray(320 * rows) { library.textColours[screen.pixels[it].toInt() and 0xFF] } }
        PixelImage(argb, 320, rows, 2, "Text ${hex(number)}")
    }
}
