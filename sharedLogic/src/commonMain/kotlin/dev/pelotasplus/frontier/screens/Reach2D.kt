package dev.pelotasplus.frontier.screens

import dev.pelotasplus.frontier.numbers.s16

/** So many points beside a place a finger still means it. */
internal const val FINGER = 8

/** The place at a point: the last that holds it, as a click of the mouse has it, else the nearest within [reach], and of equals the last. */
fun List<Area>.nearest(x: Int, y: Int, reach: Int = FINGER): Area? {
    var best: Area? = null
    var least = reach
    for (area in this) area.beside(x, y).let {
        if (it <= least) {
            best = area
            least = it
        }
    }
    return best
}

/**
 * The button whose words stand at a point: right of it, with no other column between, and at most [FINGER] above or below. Where two stand side by side
 * nobody knows which is meant.
 */
fun List<Area>.byItsWords(x: Int, y: Int): Area? {
    fun Area.away() = maxOf(s16(top) - y, y - s16(bottom), 0)
    val row = filter { s16(it.right) < x && it.away() <= FINGER }
    val column = row.maxOfOrNull { s16(it.left) } ?: return null
    val button = row.filter { s16(it.left) == column }.minBy { it.away() }
    return button.takeIf { row.none { other -> s16(other.left) < column && column - s16(other.right) <= FINGER } }
}

/** How far a point is from its edge, the longer of both ways; 0 inside. */
private fun Area.beside(x: Int, y: Int) = maxOf(s16(left) - x, x - s16(right), s16(top) - y, y - s16(bottom)).coerceAtLeast(0)

/** A point where a click means this [area] and none that lies over it: the middle if it can be. */
internal fun List<Area>.pointIn(area: Area): Pair<Int, Int> {
    fun isIts(x: Int, y: Int) = last { it.holds(x, y) } === area
    val x = s16(area.left) + s16(area.right) shr 1
    val y = s16(area.top) + s16(area.bottom) shr 1
    if (!isIts(x, y)) for (down in s16(area.top)..s16(area.bottom)) for (across in s16(area.left)..s16(area.right)) if (isIts(across, down)) return across to down
    return x to y
}

/**
 * What a finger chooses: an [area], where a click of the mouse means it ([place]), or, where the mouse has nothing, the [key] that does.
 * [isBar]: it is no button but a scale, and where on it the finger is counts. The same area on another page is another choice ([page]).
 */
class Choice(val area: Area, val key: Int?, val isBar: Boolean, val place: Pair<Int, Int>, private val page: List<Int>) {
    fun isSame(other: Choice?) = other != null && other.page == page && other.key == key && other.area.let {
        it.code == area.code && it.left == area.left && it.top == area.top && it.right == area.right && it.bottom == area.bottom
    }
}
