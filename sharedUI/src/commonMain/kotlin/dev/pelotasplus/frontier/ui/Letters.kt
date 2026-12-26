package dev.pelotasplus.frontier.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp

/** The answer that stood in the printed manual, for who has none: [right] is marked. They leave the keyboard to the game. */
@Composable
fun Letters(right: Int, modifier: Modifier = Modifier, onLetter: (Int) -> Unit) = FlowRow(modifier.padding(4.dp), Arrangement.Center) {
    for (n in 0..<26) Text(
        ('A' + n).toString(),
        Modifier.testTag("letter ${'A' + n}").focusProperties { canFocus = false }.selectable(n == right) { onLetter(n) }
            .background(if (n == right) Color(0xFF2E7D32) else Color.Transparent).widthIn(min = 24.dp).padding(6.dp),
        color = Color.White, textAlign = TextAlign.Center,
    )
}
