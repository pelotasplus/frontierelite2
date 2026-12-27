package dev.pelotasplus.frontier.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.testTag
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Puts it at a place of the window's. */
@Composable
internal fun Modifier.at(room: Room): Modifier = with(LocalDensity.current) { offset { IntOffset(room.left, room.top) }.size(room.width.toDp(), room.height.toDp()) }

/** The buttons as they are seen and told; whose finger is on them the window itself settles. [onTold] is a screen reader's click. */
@Composable
internal fun Pad(pad: List<Placed>, pressed: Set<PadKey>, onTold: (PadKey) -> Unit) = pad.forEach { (key, room) ->
    Box(
        Modifier.at(room).clearAndSetSemantics {
            testTag = "pad ${key.name}"
            role = Role.Button
            contentDescription = key.spoken
            onClick { onTold(key); true }
        }.border(1.dp, Color(0x66FFFFFF), RoundedCornerShape(8.dp)).background(if (key in pressed) Color(0x55FFFFFF) else Color.Transparent, RoundedCornerShape(8.dp)),
        Alignment.Center,
    ) { Text(key.word, color = Color(0xCCFFFFFF), fontSize = if (key.word.length > 1) 14.sp else 20.sp) }
}

private operator fun Placed.component1() = key
private operator fun Placed.component2() = room
