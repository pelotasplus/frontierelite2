package dev.pelotasplus.frontier.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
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
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.pelotasplus.frontier.audio.Card
import dev.pelotasplus.frontier.draw.Framebuffer
import dev.pelotasplus.frontier.screens.Hands

/** The game itself: a pass every 40 ms, its keys and its mouse. */
@Composable
fun GameScreen(session: Session, onCard: (Card) -> Unit = { session.card = it }, onLook: (Look2D) -> Unit = { session.look = it }, onGuide: () -> Unit = {}, onLibrary: () -> Unit) {
    val focus = remember { FocusRequester() }
    var seen by remember(session) { mutableStateOf(Seen(session.shown)) }
    // The game draws its own pointer into its picture.
    var isPointed by remember(session) { mutableStateOf(session.shown.hasPointer) }
    var wanted by remember(session) { mutableStateOf(session.wanted) }
    var under by remember(session) { mutableStateOf<Under?>(null) }
    var hands by remember(session) { mutableStateOf(session.hands) }
    var pressed by remember(session) { mutableStateOf(emptySet<PadKey>()) }
    val toLibrary by rememberUpdatedState(onLibrary)
    val toLook by rememberUpdatedState(onLook)

    val isFocused = LocalWindowInfo.current.isWindowFocused
    LaunchedEffect(isFocused) { if (isFocused) focus.requestFocus() else session.forgetKeys() }
    LaunchedEffect(session) {
        session.forgetKeys()
        focus.requestFocus()
        val pace = Pace()
        while (true) withFrameNanos { now ->
            if (pace.isDue(now)) {
                session.pass()
                seen = Seen(session.shown)
                isPointed = session.shown.hasPointer
                wanted = session.wanted
                under = session.fingers.shown
                hands = session.hands
                pressed = session.grip.pressed
            }
        }
    }
    Column(
        Modifier.fillMaxSize().background(Color.Black).testTag("game")
            .onPreviewKeyEvent { event -> session.take(event, { toLook(session.look.next()) }) { toLibrary() }.also { if (it) session.untouched() } }
            .onFocusChanged { if (!it.hasFocus) session.forgetKeys() }
            .focusRequester(focus).focusable().safeDrawingPadding(),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
            val density = LocalDensity.current.density
            val layout = session.layout(constraints.maxWidth, constraints.maxHeight, density, hands)
            SideEffect { session.rows = layout.stage.height }
            Picture(session, seen, isPointed, under, layout.stage, onPress = { focus.requestFocus() }) {
                under = session.fingers.shown
                pressed = session.grip.pressed
            }
            Pad(layout.pad, pressed, session::told)
            val sound = @Composable { SmallButton("Sound: ${session.card.word}", layout.corner != null) { onCard(session.card.next()) } }
            val library = @Composable { modifier: Modifier -> SmallButton("Library", layout.corner != null, modifier) { toLibrary() } }
            val look = @Composable { name: String, modifier: Modifier -> if (session.canSharpen) SmallButton(name, layout.corner != null, modifier) { toLook(session.look.next()) } }
            when (val corner = layout.corner) {
                null -> Row(Modifier.align(Alignment.TopEnd)) {
                    if (session.isOpening) SmallButton(HOW_TO_PLAY, false) { onGuide() }
                    sound()
                    look("Picture: ${session.look.word}", Modifier)
                    library(Modifier)
                }
                else -> Column(Modifier.at(corner)) {
                    sound()
                    Row { look(session.look.word, Modifier.weight(1f).semantics { contentDescription = "Picture: ${session.look.word}" }); library(Modifier.weight(1f)) }
                }
            }
        }
        // The picture makes room for them.
        val right = wanted
        if (!session.hasPad) right?.let { Letters(it, onLetter = session::letter) } else when (hands) {
            Hands.WRITING -> Writing(session::tap)
            Hands.ASKED -> Answer(session::tap)
            else -> if (right != null) LargeLetters(right, session::tap)
        }
        session.saves.line?.let { Text(it, Modifier.padding(4.dp), color = Color.White, fontSize = 14.sp) }
    }
}

/** With the buttons when there are any. */
private fun Session.layout(width: Int, height: Int, density: Float, hands: Hands) = if (hasPad) layoutOf(width, height, density, hands) else HandsLayout(stageIn(width, height))

/** A screen reader clicks a button: it is down for one pass. */
private fun Session.told(key: PadKey) {
    down(key.code, key, key.scan)
    up(key)
}

/** The game's picture on the [stage], and what is [under] a finger. All fingers of the window are heard here, those on the buttons too. [onPress] is any press, [onFinger] anything a finger did. */
@Composable
private fun Picture(session: Session, seen: Seen, isPointed: Boolean, under: Under?, stage: Stage, onPress: () -> Unit, onFinger: () -> Unit) {
    var isOverStage by remember { mutableStateOf(false) }
    Canvas(
        Modifier.fillMaxSize().pointerHoverIcon(if (isPointed && isOverStage) NO_POINTER else PointerIcon.Default).pointerInput(session) {
            // A button that is up tells no earlier place.
            var mouse = Offset.Unspecified
            awaitPointerEventScope {
                while (true) {
                    val event = awaitPointerEvent()
                    if (event.type == PointerEventType.Press) onPress()
                    // By what is there now, not by what was when the window was last drawn.
                    val layout = session.layout(size.width, size.height, density, session.hands)
                    if (event.changes.first().type == PointerType.Mouse) {
                        if (event.type == PointerEventType.Press || event.type == PointerEventType.Move && mouse != event.changes.first().position) session.untouched()
                        isOverStage = session.take(event, layout.stage) && event.type != PointerEventType.Exit
                        mouse = event.changes.first().position
                    } else {
                        isOverStage = false
                        event.changes.forEach { session.take(it, layout, SLACK.toPx()) }
                        // Nothing moves under a finger: only when the last one is up the buttons come.
                        if (event.changes.none { it.pressed }) session.touched()
                    }
                    onFinger()
                }
            }
        },
    ) {
        if (stage.width > 0 && stage.height > 0) {
            with(seen) { draw(stage) }
            under?.let { loupe(seen.image, stage, it) }
        }
    }
}

/** How far beside its button a thumb may roll. */
private val SLACK = 12.dp

/** Whether the mouse is over the picture. */
private fun Session.take(event: PointerEvent, stage: Stage): Boolean {
    val mouse = event.changes.first()
    val place = stage.place(mouse.position.x.toInt(), mouse.position.y.toInt())
    val isClick = buttons(event.buttons.isPrimaryPressed, event.buttons.isSecondaryPressed)
    if (stage.width > 0 && stage.height > 0) mouse.positionChange().let { move(it.x * Framebuffer.WIDTH / stage.width, it.y * Framebuffer.HEIGHT / stage.height) }
    if (place == null) return false
    if (!event.buttons.isSecondaryPressed) point(place)
    if (isClick) click(place)
    return true
}

/**
 * A finger is a button's when it goes down on one, else the picture's. One that goes up and is taken already was called off by the system: a call comes, or a
 * gesture of its own began.
 */
private fun Session.take(finger: PointerInputChange, layout: HandsLayout, slack: Float) {
    val (x, y) = finger.position
    val id = finger.id.value
    val button = if (finger.changedToDown()) layout.pad.lastOrNull { it.room.holds(x, y) } else null
    when {
        finger.changedToUpIgnoreConsumed() && finger.isConsumed -> {
            fingers.cancel()
            grip.cancel()
        }
        button != null -> grip.down(id, button)
        grip.has(id) -> if (finger.changedToUp()) grip.up(id) else grip.move(id, x, y, slack)
        else -> fingers.take(finger, layout.stage)
    }
}

private fun Fingers.take(finger: PointerInputChange, stage: Stage) {
    if (stage.width <= 0 || stage.height <= 0) return cancel()
    val x = (finger.position.x - stage.left) * Framebuffer.WIDTH / stage.width
    val y = (finger.position.y - stage.top) * Framebuffer.HEIGHT / stage.height
    when {
        finger.changedToDown() -> down(finger.id.value, x, y)
        finger.changedToUp() -> up(finger.id.value)
        finger.pressed && finger.positionChanged() -> move(finger.id.value, x, y)
    }
}

/** Beside the picture where there is room, else over its corner. It never takes the keyboard away from the game. */
@Composable
private fun SmallButton(name: String, isForThumbs: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) = Text(
    name,
    modifier.focusProperties { canFocus = false }.clickable(onClick = onClick).then(if (isForThumbs) Modifier.fillMaxWidth().height(44.dp) else Modifier).padding(8.dp),
    color = Color(0x99FFFFFF), fontSize = 12.sp, maxLines = 1,
)

/** With these a key is not the game's, whatever it is. */
internal fun KeyEvent.isForTheWindow() = isCtrlPressed || isAltPressed || isMetaPressed

/** With Alt the arrows move the pointer, two keys are its buttons, and a jump is forced. */
private val WITH_ALT = setOf(
    Button.AltLeft, Button.AltRight, Button.DirectionLeft, Button.DirectionRight, Button.DirectionUp, Button.DirectionDown,
    Button.NumPad4, Button.NumPad6, Button.NumPad8, Button.NumPad2, Button.Insert, Button.MoveHome, Button.F8,
)

/** Whether the game has it; if not, it is left to the window, as are those with Ctrl or Command and most with Alt. */
private fun Session.take(event: KeyEvent, onLook: () -> Unit, onLibrary: () -> Unit): Boolean {
    // Its way up is for whoever had its way down, whatever it writes by now.
    if (event.type == KeyEventType.KeyUp) return if (event.key == Button.Unknown) nameless() else up(event.key)
    val code = codeOf(event.key, event.utf16CodePoint, event.isShiftPressed)
    val scan = scanOf(event.key)
    if (code == null && scan == null && event.key != Button.Tab) return false
    val by = if (event.key == Button.Unknown) code!! else event.key
    if (event.type != KeyEventType.KeyDown || event.isForTheWindow() && (event.isCtrlPressed || event.isMetaPressed || event.key !in WITH_ALT)) return false
    when {
        event.key == Button.Tab -> onLibrary()
        (code == 'v'.code || code == 'V'.code) && !isWriting && !event.isForTheWindow() -> if (switches(by)) onLook()
        else -> down(code, by, scan)
    }
    return true
}
