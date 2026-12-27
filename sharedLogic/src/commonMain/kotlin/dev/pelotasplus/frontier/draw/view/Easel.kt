package dev.pelotasplus.frontier.draw.view

import dev.pelotasplus.frontier.draw.Colours
import dev.pelotasplus.frontier.draw.paint.Canvas
import dev.pelotasplus.frontier.draw.paint.DrawList
import dev.pelotasplus.frontier.draw.paint.Painter

/** The one place where a complete list becomes a picture. */
class Easel(private val painter: Painter) {
    /** For tests: told of each list when its colours have their numbers, and of what the [canvas] held before and holds after it. */
    internal var seen: ((list: DrawList, colours: Colours, before: ByteArray, canvas: Canvas) -> Unit)? = null

    /** Over what is on the [canvas], or over the colour [behind] all. */
    fun paint(world: World, list: DrawList, canvas: Canvas, behind: Int?) {
        if (behind != null) canvas.clear(behind)
        world.colours.settle()
        val before = if (seen == null) null else canvas.pixels.copyOf()
        painter.paint(list, world.colours, canvas)
        if (before != null) seen?.invoke(list, world.colours, before, canvas)
        world.colours.air = list.air ?: world.air
    }
}
