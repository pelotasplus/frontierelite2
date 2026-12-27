package dev.pelotasplus.frontier.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.ui.input.pointer.PointerEvent
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.changedToDown
import androidx.compose.ui.input.pointer.changedToUp
import androidx.compose.ui.input.pointer.changedToUpIgnoreConsumed
import androidx.compose.ui.input.pointer.isPrimaryPressed
import androidx.compose.ui.input.pointer.isSecondaryPressed
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.pelotasplus.frontier.audio.Card
import dev.pelotasplus.frontier.draw.Framebuffer
import dev.pelotasplus.frontier.screens.Shown

private fun Shown.image(): ImageBitmap {
    val colours = palette.argb()
    return uploadPixels(IntArray(pixels.size) { colours[pixels[it].toInt() and 0xFF] }, Framebuffer.WIDTH, Framebuffer.HEIGHT)
}

/** The game itself: a pass every 40 ms, its keys and its mouse. */
@Composable
fun GameScreen(session: Session, onCard: (Card) -> Unit = { session.card = it }, onLibrary: () -> Unit) {
    val focus = remember { FocusRequester() }
    var image by remember(session) { mutableStateOf(session.shown.image()) }
    // The game draws its own pointer into its picture.
    var isPointed by remember(session) { mutableStateOf(session.shown.hasPointer) }
    var wanted by remember(session) { mutableStateOf(session.wanted) }
    var under by remember(session) { mutableStateOf<Under?>(null) }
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
                isPointed = session.shown.hasPointer
                wanted = session.wanted
                under = session.fingers.shown
            }
        }
    }
    Column(
        Modifier.fillMaxSize().background(Color.Black).testTag("game")
            .onPreviewKeyEvent { session.take(it) { toLibrary() } }
            .onFocusChanged { if (!it.hasFocus) session.forgetKeys() }
            .focusRequester(focus).focusable().safeDrawingPadding(),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(Modifier.weight(1f)) {
            Picture(session, image, isPointed, under, onPress = { focus.requestFocus() }) { under = session.fingers.shown }
            Row(Modifier.align(Alignment.TopEnd)) {
                SmallButton("Sound: ${session.card.word}") { onCard(session.card.next()) }
                SmallButton("Library") { toLibrary() }
            }
        }
        // The picture makes room for them.
        wanted?.let { Letters(it, onLetter = session::letter) }
        session.saves.line?.let { Text(it, Modifier.padding(4.dp), color = Color.White, fontSize = 14.sp) }
    }
}

/** The game's picture, as large as there is room, and what is [under] a finger. [onPress] is any press on it or beside it, [onFinger] anything a finger did. */
@Composable
private fun Picture(session: Session, image: ImageBitmap, isPointed: Boolean, under: Under?, onPress: () -> Unit, onFinger: () -> Unit) {
    var isOverStage by remember { mutableStateOf(false) }
    Canvas(
        Modifier.fillMaxSize().pointerHoverIcon(if (isPointed && isOverStage) NO_POINTER else PointerIcon.Default).pointerInput(session) {
            awaitPointerEventScope {
                while (true) {
                    val event = awaitPointerEvent()
                    if (event.type == PointerEventType.Press) onPress()
                    val stage = stageIn(size.width, size.height)
                    isOverStage = session.take(event, stage) && event.type != PointerEventType.Exit
                    onFinger()
                }
            }
        },
    ) {
        val stage = stageIn(size.width.toInt(), size.height.toInt())
        if (stage.width > 0 && stage.height > 0) {
            drawImage(image, dstOffset = IntOffset(stage.left, stage.top), dstSize = IntSize(stage.width, stage.height), filterQuality = FilterQuality.None)
            under?.let { loupe(image, stage, it) }
        }
    }
}

/** Whether the mouse is over the picture. */
private fun Session.take(event: PointerEvent, stage: Stage): Boolean {
    val mouse = event.changes.first()
    val place = stage.place(mouse.position.x.toInt(), mouse.position.y.toInt())
    if (mouse.type != PointerType.Mouse) {
        event.changes.forEach { fingers.take(it, stage) }
        return false
    }
    val isClick = buttons(event.buttons.isPrimaryPressed, event.buttons.isSecondaryPressed)
    if (stage.width > 0 && stage.height > 0) mouse.positionChange().let { move(it.x * Framebuffer.WIDTH / stage.width, it.y * Framebuffer.HEIGHT / stage.height) }
    if (place == null) return false
    if (!event.buttons.isSecondaryPressed) point(place)
    if (isClick) click(place)
    return true
}

/** One that goes up and is taken already was called off by the system: a call comes, or a gesture of its own began. */
private fun Fingers.take(finger: PointerInputChange, stage: Stage) {
    if (stage.width <= 0 || stage.height <= 0) return cancel()
    val x = (finger.position.x - stage.left) * Framebuffer.WIDTH / stage.width
    val y = (finger.position.y - stage.top) * Framebuffer.HEIGHT / stage.height
    when {
        finger.changedToDown() -> down(finger.id.value, x, y)
        finger.changedToUp() -> up(finger.id.value)
        finger.changedToUpIgnoreConsumed() -> cancel()
        finger.pressed && finger.positionChanged() -> move(finger.id.value, x, y)
    }
}

/** Beside the picture where there is room, else over its corner. It never takes the keyboard away from the game. */
@Composable
private fun SmallButton(name: String, onClick: () -> Unit) = Text(
    name, Modifier.focusProperties { canFocus = false }.clickable(onClick = onClick).padding(8.dp), color = Color(0x99FFFFFF), fontSize = 12.sp,
)

/** With these a key is not the game's, whatever it is. */
internal fun KeyEvent.isForTheWindow() = isCtrlPressed || isAltPressed || isMetaPressed

/** With Alt the arrows move the pointer, two keys are its buttons, and a jump is forced. */
private val WITH_ALT = setOf(
    Button.AltLeft, Button.AltRight, Button.DirectionLeft, Button.DirectionRight, Button.DirectionUp, Button.DirectionDown,
    Button.NumPad4, Button.NumPad6, Button.NumPad8, Button.NumPad2, Button.Insert, Button.MoveHome, Button.F8,
)

/** Whether the game has it; if not, it is left to the window, as are those with Ctrl or Command and most with Alt. */
private fun Session.take(event: KeyEvent, onLibrary: () -> Unit): Boolean {
    // Its way up is for whoever had its way down, whatever it writes by now.
    if (event.type == KeyEventType.KeyUp) return if (event.key == Button.Unknown) nameless() else up(event.key)
    val code = codeOf(event.key, event.utf16CodePoint, event.isShiftPressed)
    val scan = scanOf(event.key)
    if (code == null && scan == null && event.key != Button.Tab) return false
    val by = if (event.key == Button.Unknown) code!! else event.key
    if (event.type != KeyEventType.KeyDown || event.isForTheWindow() && (event.isCtrlPressed || event.isMetaPressed || event.key !in WITH_ALT)) return false
    if (event.key == Button.Tab) onLibrary() else down(code, by, scan)
    return true
}
