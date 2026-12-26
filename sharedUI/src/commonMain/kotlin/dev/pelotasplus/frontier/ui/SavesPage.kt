package dev.pelotasplus.frontier.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

/** The saves, and how they come from another machine and go there. They are the original's own files. */
@Composable
fun SavesPage(saves: Saves) {
    var answer by remember { mutableStateOf<String?>(null) }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        saves.place?.let { Text("They are files in $it. Those of the DOS game can be put there before the start.") }
        if (saves.takesFiles) Button({ saves.take { answer = it } }) { Text("Take in a file") }
        for (line in listOfNotNull(answer, saves.line)) Text(line, color = MaterialTheme.colorScheme.error)
        if (saves.names.isEmpty()) Text("Nothing is saved yet. In the game: Esc twice, then F8.")
        LazyColumn(Modifier.weight(1f)) {
            items(saves.names) { name ->
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(name)
                    if (saves.takesFiles) TextButton({ saves.give(name) }) { Text("Give as a file") }
                }
            }
        }
    }
}
