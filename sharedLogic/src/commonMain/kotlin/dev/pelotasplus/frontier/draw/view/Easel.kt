package dev.pelotasplus.frontier.draw.view

import dev.pelotasplus.frontier.draw.Colours
import dev.pelotasplus.frontier.draw.Framebuffer
import dev.pelotasplus.frontier.draw.paint.Canvas
import dev.pelotasplus.frontier.draw.paint.DrawList
import dev.pelotasplus.frontier.draw.paint.Painter
import dev.pelotasplus.frontier.draw.sharp.Mesh
import dev.pelotasplus.frontier.draw.sharp.SharpPainter

/** A view as triangles, in the numbers of the colours: the [mesh] lies on the picture [under] it, or on the colour [behind] where there is none. */
class Laid(val under: ByteArray?, val behind: Int, val mesh: Mesh) : Framebuffer.Layer

/** The one place where a complete list becomes a picture, and at once the sharp one too, while the colours have their numbers. */
class Easel(private val painter: Painter, sharp: () -> SharpPainter) {
    private val sharp by lazy(sharp)

    /** For tests: told of each list when its colours have their numbers, and of what the [canvas] held before and holds after it. */
    internal var seen: ((list: DrawList, colours: Colours, before: ByteArray, canvas: Canvas) -> Unit)? = null

    /** Over what the view [on] the screen holds, or over the colour [behind] all; without a screen what is on the [canvas] stays under it. */
    fun paint(world: World, list: DrawList, canvas: Canvas, behind: Int?, on: Framebuffer? = null) {
        if (behind != null) canvas.clear(behind) else on?.pixels?.copyInto(canvas.pixels, 0, 0, Framebuffer.VIEW)
        world.colours.settle()
        val before = if (seen == null) null else canvas.pixels.copyOf()
        painter.paint(list, world.colours, canvas)
        if (before != null) seen?.invoke(list, world.colours, before, canvas)
        if (on != null) {
            val rows = world.rows
            // A list that was begun before anybody wanted the sharp picture has nothing to make it from.
            val laid = if (rows == null || !list.hasForms) null else
                Laid(if (behind == null) on.pixels.copyOf(Framebuffer.VIEW) else null, behind ?: 0, sharp.paint(list, world.colours, rows))
            canvas.pixels.copyInto(on.pixels, 0, 0, Framebuffer.VIEW)
            on.lay(laid)
        }
        world.colours.air = list.air ?: world.air
    }
}
