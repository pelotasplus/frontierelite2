package dev.pelotasplus.frontier.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import dev.pelotasplus.frontier.galaxy.StarNumber

/** Any star of the galaxy by name or place, with its neighbours and its bodies. */
@Composable
fun SystemsPage(library: Library, typed: MutableState<String>) {
    var text by typed
    val search = remember { StarSearch(library.galaxy) }
    val found = remember(text) { search.find(text) }
    var chosen by remember(text) {
        mutableStateOf(
            when (found) {
                is StarSearch.Result.One -> found.number
                is StarSearch.Result.Many -> found.numbers.first()
                is StarSearch.Result.Nothing -> null
            },
        )
    }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        OutlinedTextField(text, { text = it }, Modifier.fillMaxWidth(), label = { Text("A star's name, or x, y or x, y, n") }, singleLine = true)
        if (found is StarSearch.Result.Nothing) Text(found.message)
        chosen?.let { number ->
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                LazyColumn(Modifier.weight(1f).fillMaxHeight()) {
                    items(List(library.galaxy.count(number.square)) { StarNumber(number.square, it) }, { it.bits }) { one ->
                        val colour = if (one == number) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent
                        Column(Modifier.fillMaxWidth().background(colour).clickable { chosen = one }.padding(8.dp, 4.dp)) {
                            Text(library.name(one))
                            Text(library.kind(one), style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
                key(number) { SystemList(library, number, Modifier.weight(3f).fillMaxHeight()) }
            }
        }
    }
}

@Composable
private fun SystemList(library: Library, number: StarNumber, modifier: Modifier) {
    val about = remember { library.about(number) }
    val bodies = remember { library.system(number) }
    LazyColumn(modifier) {
        item {
            Text("${library.name(number)}   ${library.lightYears(number)} light years from Sol", style = MaterialTheme.typography.titleMedium)
            for (line in about) Text(line, style = MaterialTheme.typography.bodyMedium)
        }
        items(bodies) { body ->
            Column(Modifier.padding(start = (24 * body.depth).dp, top = 10.dp)) {
                Text(body.name, color = MaterialTheme.colorScheme.primary)
                Text(body.kind, style = MaterialTheme.typography.bodyMedium)
                if (body.facts.isNotEmpty()) Text(body.facts.joinToString("  ·  "), style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}
