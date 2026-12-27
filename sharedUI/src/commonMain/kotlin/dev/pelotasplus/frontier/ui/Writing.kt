package dev.pelotasplus.frontier.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import androidx.compose.ui.unit.sp

/** One key of the rows: what stands on it, how a test finds it, and what it writes. */
private class Written(val word: String, val tag: String, val code: Int, val isMarked: Boolean = false)

private fun letters(small: Boolean, right: Int? = null) = List(26) { Written(('A' + it).toString(), "letter ${'A' + it}", (if (small) 'a' else 'A').code + it, it == right) }

/** For the name of a save: what the original takes, its letters as its lists show them. */
@Composable
internal fun Writing(onKey: (Int) -> Unit) =
    Rows(letters(small = false) + List(10) { Written("$it", "letter $it", '0'.code + it) } + Written("_", "letter _", '_'.code) + Written("Del", "Delete", 8) + Written("OK", "OK", 0x0D), A_ROW, onKey)

/** Whether a file is to be deleted. */
@Composable
internal fun Answer(onKey: (Int) -> Unit) = Rows(listOf(Written("Yes", "Yes", 'y'.code), Written("No", "No", 'n'.code)), 2, onKey)

/** [Letters] large enough for a finger. */
@Composable
internal fun LargeLetters(right: Int, onKey: (Int) -> Unit) = Rows(letters(small = true, right), A_ROW, onKey)

/** As many in a row as fit, at most [most]. They leave the keyboard to the game. */
@Composable
private fun Rows(keys: List<Written>, most: Int, onKey: (Int) -> Unit) = BoxWithConstraints(Modifier.fillMaxWidth().padding(top = 4.dp), Alignment.TopCenter) {
    val each = (maxWidth / LEAST).toInt().coerceIn(1, most)
    // Whole ones, or what is rounded up for the first is missing for the last.
    val wide = min((maxWidth / each).value.toInt().dp, if (most == A_ROW) MOST else WIDE)
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        for (row in keys.chunked(each)) Row {
            for (key in row) Box(
                Modifier.width(wide).height(LEAST).testTag(key.tag).semantics { selected = key.isMarked }.focusProperties { canFocus = false }
                    .clickable(role = Role.Button) { onKey(key.code) }.padding(horizontal = 1.dp)
                    .border(1.dp, Color(0x66FFFFFF), RoundedCornerShape(6.dp)).background(if (key.isMarked) Color(0xFF2E7D32) else Color.Transparent, RoundedCornerShape(6.dp)),
                Alignment.Center,
            ) { Text(key.word, color = Color.White, fontSize = 16.sp) }
        }
    }
}

/** Half of the alphabet; and what a thumb needs of each, and wants at most. */
private const val A_ROW = 13
private val LEAST = 44.dp
private val MOST = 60.dp
private val WIDE = 160.dp
