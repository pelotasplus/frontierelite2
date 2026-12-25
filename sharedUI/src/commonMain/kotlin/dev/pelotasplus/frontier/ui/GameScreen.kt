package dev.pelotasplus.frontier.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.input.key.Key as Button
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.key.utf16CodePoint
import androidx.compose.ui.input.pointer.changedToDown
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.pelotasplus.frontier.draw.Framebuffer
import dev.pelotasplus.frontier.screens.Key
import dev.pelotasplus.frontier.screens.Shown

private fun Shown.image(): ImageBitmap {
    val colours = palette.argb()
    return uploadPixels(IntArray(pixels.size) { colours[pixels[it].toInt() and 0xFF] }, Framebuffer.WIDTH, Framebuffer.HEIGHT)
}

/** The game itself: a pass every 40 ms, its keys and its clicks. */
@Composable
fun GameScreen(session: Session, onLibrary: () -> Unit) {
    val focus = remember { FocusRequester() }
    var image by remember(session) { mutableStateOf(session.shown.image()) }
    var isScene by remember(session) { mutableStateOf(session.now is Session.Scene) }
    val toLibrary by rememberUpdatedState(onLibrary)

    val isFocused = LocalWindowInfo.current.isWindowFocused
    LaunchedEffect(isFocused) { if (isFocused) focus.requestFocus() else session.forgetKeys() }
    LaunchedEffect(session) {
        session.forgetKeys()
        focus.requestFocus()
        val pace = Pace()
        while (true) withFrameNanos { now ->
            if (pace.isDue(now)) {
                session.pass()
                image = session.shown.image()
                isScene = session.now is Session.Scene
            }
        }
    }
    Box(
        Modifier.fillMaxSize().background(Color.Black).testTag("game")
            .onPreviewKeyEvent { session.take(it) { toLibrary() } }
            .onFocusChanged { if (!it.hasFocus) session.forgetKeys() }
            .focusRequester(focus).focusable(),
    ) {
        Canvas(
            Modifier.fillMaxSize().safeDrawingPadding().pointerInput(session) {
                awaitPointerEventScope {
                    while (true) for (change in awaitPointerEvent().changes) if (change.changedToDown()) {
                        focus.requestFocus()
                        stageIn(size.width, size.height).place(change.position.x.toInt(), change.position.y.toInt())?.let(session::click)
                    }
                }
            },
        ) {
            val stage = stageIn(size.width.toInt(), size.height.toInt())
            if (stage.width > 0 && stage.height > 0) {
                drawImage(image, dstOffset = IntOffset(stage.left, stage.top), dstSize = IntSize(stage.width, stage.height), filterQuality = FilterQuality.None)
            }
        }
        Row(Modifier.align(Alignment.TopEnd).safeDrawingPadding()) {
            if (isScene) SmallButton("Back") { session.press(Key.ESCAPE) }
            SmallButton("Library") { toLibrary() }
        }
    }
}

/** Beside the picture where there is room, else over its corner. It never takes the keyboard away from the game. */
@Composable
private fun SmallButton(name: String, onClick: () -> Unit) = Text(
    name, Modifier.focusProperties { canFocus = false }.clickable(onClick = onClick).padding(8.dp), color = Color(0x99FFFFFF), fontSize = 12.sp,
)

/** With these a key is not the game's, whatever it is. */
internal fun KeyEvent.isForTheWindow() = isCtrlPressed || isAltPressed || isMetaPressed

/** Whether the game has it; if not, it is left to the window, as are all with Ctrl, Alt or Command. */
private fun Session.take(event: KeyEvent, onLibrary: () -> Unit): Boolean {
    val code = codeOf(event.key, event.utf16CodePoint, event.isShiftPressed)
    val by = if (event.key == Button.Unknown) code ?: return false else event.key
    if (event.type == KeyEventType.KeyUp) {
        up(by)
        return code != null
    }
    if (event.type != KeyEventType.KeyDown || event.isForTheWindow()) return false
    if (event.key == Button.Tab) {
        onLibrary()
        return true
    }
    if (code != null) down(code, by)
    return code != null
}
