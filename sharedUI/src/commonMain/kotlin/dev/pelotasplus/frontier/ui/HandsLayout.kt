package dev.pelotasplus.frontier.ui

import dev.pelotasplus.frontier.screens.Hands
import dev.pelotasplus.frontier.screens.Key
import kotlin.math.ceil
import kotlin.math.roundToInt

/** A button for the thumbs: [word] stands on it and [spoken] tells what it does. It is a key by its number, by what it writes, or both. */
enum class PadKey(val word: String, val spoken: String, val scan: Int? = null, val code: Int? = null, val isRepeated: Boolean = false) {
    ESCAPE("Esc", "Stop the time, then the preferences", code = Key.ESCAPE),
    SLOWER_TIME("«", "Slower time", code = '['.code),
    FASTER_TIME("»", "Faster time", code = ']'.code),
    VIEW("View", "The next view", code = Key.F1),

    // Without what they write: that would save on the page of the files.
    FASTER("Faster", "Faster", scan = 0x1C),
    SLOWER("Slower", "Slower", scan = 0x36),
    FIRE("Fire", "Fire", scan = 0x39, code = Key.SPACE),
    UP("▲", "Up", scan = 0xC8),
    DOWN("▼", "Down", scan = 0xD0),
    LEFT("◀", "Left", scan = 0xCB),
    RIGHT("▶", "Right", scan = 0xCD),
    NEARER("+", "Nearer", scan = 0x0C),
    FARTHER("−", "Farther", scan = 0x0D),
    MAP_NEARER("+", "Nearer", code = 0xF7, isRepeated = true),
    MAP_FARTHER("−", "Farther", code = 0xF8, isRepeated = true),
    EARLIER("◀", "Earlier", code = Key.LEFT, isRepeated = true),
    LATER("▶", "Later", code = Key.RIGHT, isRepeated = true),
}

private val ALWAYS = listOf(PadKey.ESCAPE, PadKey.SLOWER_TIME, PadKey.FASTER_TIME, PadKey.VIEW)
private val FLYING = ALWAYS + listOf(PadKey.FASTER, PadKey.SLOWER, PadKey.FIRE)
private val ARROWS = listOf(PadKey.UP, PadKey.DOWN, PadKey.LEFT, PadKey.RIGHT)
private val ZOOM = listOf(PadKey.MAP_NEARER, PadKey.MAP_FARTHER)

/** Which buttons a screen has. */
internal fun keysOf(hands: Hands): List<PadKey> = when (hands) {
    in WITHOUT -> emptyList()
    Hands.FLIGHT -> FLYING
    Hands.OUTSIDE -> FLYING + ARROWS + listOf(PadKey.NEARER, PadKey.FARTHER)
    Hands.STARS -> ALWAYS + ARROWS + ZOOM
    Hands.GALAXY -> ALWAYS + ZOOM
    Hands.ORBITS -> ALWAYS + listOf(PadKey.EARLIER, PadKey.LATER) + ZOOM
    else -> ALWAYS
}

/** The picture is alone; under it may stand what is written with. */
private val WITHOUT = setOf(Hands.NONE, Hands.WRITING, Hands.ASKED, Hands.LETTERS)

/** A part of the window, in its pixels. */
class Room(val left: Int, val top: Int, val width: Int, val height: Int) {
    fun holds(x: Float, y: Float, beside: Float = 0f) = x >= left - beside && x < left + width + beside && y >= top - beside && y < top + height + beside
}

class Placed(val key: PadKey, val room: Room)

/** Where the picture stands, the buttons, and beside them the two for the sound and the library; null where these stand over the picture's corner. */
class HandsLayout(val stage: Stage, val pad: List<Placed> = emptyList(), val corner: Room? = null)

/** A button's place in its column, in dp: from the column's left edge, and from its top, or, below 0, from its bottom. */
private class Cell(val x: Int, val y: Int, val width: Int, val height: Int)

/** So wide is what a thumb reaches beside the picture. */
private const val COLUMN = 148
private const val THIRD = 48
private const val HALF = 73
private const val HIGH = 44
private const val FIRE_HIGH = 72
private const val GAP = 2

/** The left column is the higher one: its two of the corner, `Esc`, the time, and two for the speed. */
private const val PAD_HIGH = 6 * HIGH + 5 * GAP + 4

private val LEFT = mapOf(
    PadKey.ESCAPE to Cell(0, 2 * (HIGH + GAP), COLUMN, HIGH),
    PadKey.SLOWER_TIME to Cell(0, -(3 * HIGH + 2 * GAP), HALF, HIGH),
    PadKey.FASTER_TIME to Cell(COLUMN - HALF, -(3 * HIGH + 2 * GAP), HALF, HIGH),
    PadKey.FASTER to Cell(0, -(2 * HIGH + GAP), COLUMN, HIGH),
    PadKey.SLOWER to Cell(0, -HIGH, COLUMN, HIGH),
)

private val RIGHT = buildMap {
    put(PadKey.VIEW, Cell(0, 0, COLUMN, HIGH))
    put(PadKey.FIRE, Cell(0, -FIRE_HIGH, COLUMN, FIRE_HIGH))
    fun cross(column: Int, row: Int, vararg keys: PadKey) = keys.forEach { put(it, Cell(column * (THIRD + GAP), -(FIRE_HIGH + (3 - row) * (HIGH + GAP)), THIRD, HIGH)) }
    cross(1, 0, PadKey.UP)
    cross(0, 1, PadKey.LEFT, PadKey.EARLIER)
    cross(2, 1, PadKey.RIGHT, PadKey.LATER)
    cross(0, 2, PadKey.FARTHER, PadKey.MAP_FARTHER)
    cross(1, 2, PadKey.DOWN)
    cross(2, 2, PadKey.NEARER, PadKey.MAP_NEARER)
}

/**
 * The picture and the buttons for these [hands], in a window of [width] by [height] pixels. The buttons stand in two columns, beside the picture or below it: where
 * the picture is larger. Where it would be too small it is alone.
 */
fun layoutOf(width: Int, height: Int, density: Float, hands: Hands): HandsLayout {
    val whole = HandsLayout(stageIn(width, height))
    if (hands in WITHOUT || width <= 0 || height <= 0) return whole
    fun px(dp: Int) = (dp * density).roundToInt()
    val column = ceil(COLUMN * density).toInt()
    val beside = stageIn(width - 2 * (column + px(GAP)), height)
    val high = ceil(PAD_HIGH * density).toInt()
    val above = stageIn(width, height - high)
    val isBeside = height >= high && beside.width >= above.width
    val stage = if (isBeside) Stage(beside.left + column + px(GAP), beside.top, beside.width, beside.height) else Stage(above.left, 0, above.width, above.height)
    if (width < 2 * column + px(GAP) || stage.height * 5L < minOf(width, height) * 2L) return whole
    val top = if (isBeside) 0 else stage.height + px(GAP)
    fun room(left: Int, cell: Cell) =
        Room(left + px(cell.x), if (cell.y < 0) height - ceil(-cell.y * density).toInt() else top + px(cell.y), minOf(ceil(cell.width * density).toInt(), column - px(cell.x)), ceil(cell.height * density).toInt())
    val pad = keysOf(hands).map { key -> Placed(key, LEFT[key]?.let { room(0, it) } ?: room(width - column, RIGHT.getValue(key))) }
    return HandsLayout(stage, pad, room(0, Cell(0, 0, COLUMN, 2 * HIGH)))
}
