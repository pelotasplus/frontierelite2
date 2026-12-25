package dev.pelotasplus.frontier.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp

/** One picture of el2g.grf, four times its size. */
@Composable
fun PicturesPage(library: Library, typed: MutableState<String>) {
    var text by typed
    val last = library.pictures.lastIndex
    val number = text.trim().toIntOrNull()
    val picture = number?.let { library.pictures.getOrNull(it) }
    fun turn(by: Int) {
        text = ((number ?: 0).coerceIn(0, last) + by + last + 1).mod(last + 1).toString()
    }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Button({ turn(-1) }) { Text("<") }
            OutlinedTextField(
                text, { text = it }, Modifier.width(100.dp).testTag("number"),
                singleLine = true, isError = picture == null, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            )
            Button({ turn(1) }) { Text(">") }
            Text(if (picture == null) "0 to $last" else "${picture.width} x ${picture.height}   palette ${library.paletteOf(picture)}")
        }
        if (picture != null) {
            val argb = remember(picture) { library.argb(picture) }
            Column(Modifier.verticalScroll(rememberScrollState()).horizontalScroll(rememberScrollState())) {
                // Grey shows where a picture is seen through.
                PixelImage(argb, picture.width, picture.height, 4, "Picture ${picture.number}", Modifier.background(SEEN_THROUGH))
            }
        } else {
            Text("There is no such picture.", color = MaterialTheme.colorScheme.error)
        }
    }
}

private val SEEN_THROUGH = Color(0xFF404048)
