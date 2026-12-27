package dev.pelotasplus.frontier.ui

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import dev.pelotasplus.frontier.draw.Framebuffer
import kotlin.math.roundToInt

/** A box in the window's pixels, and the point of the picture in its upper left corner. */
internal class Loupe(val left: Int, val top: Int, val width: Int, val height: Int, val fromX: Int, val fromY: Int) {
    companion object {
        /** So many points of the picture, and so many times larger: half of the picture is more than it takes. */
        const val WIDE = 48
        const val HIGH = 30
        const val LARGER = 3

        /** Between a finger and what it would cover. */
        const val FREE_ABOVE = 12
        const val FREE_BESIDE = 16
    }
}

/** Above the finger, and where there is no room, beside it, on the side with more of it. */
internal fun loupeAt(stage: Stage, x: Int, y: Int): Loupe {
    fun across(points: Int) = stage.width * points / Framebuffer.WIDTH
    fun down(points: Int) = stage.height * points / Framebuffer.HEIGHT
    val wide = Loupe.WIDE * Loupe.LARGER
    val high = Loupe.HIGH * Loupe.LARGER
    val left = when {
        y - Loupe.FREE_ABOVE >= high -> (x - wide / 2).coerceIn(0, Framebuffer.WIDTH - wide)
        x > Framebuffer.WIDTH / 2 -> x - Loupe.FREE_BESIDE - wide
        else -> x + Loupe.FREE_BESIDE
    }
    return Loupe(
        stage.left + across(left), stage.top + down((y - Loupe.FREE_ABOVE - high).coerceAtLeast(0)), across(wide), down(high),
        (x - Loupe.WIDE / 2).coerceIn(0, Framebuffer.WIDTH - Loupe.WIDE), (y - Loupe.HIGH / 2).coerceIn(0, Framebuffer.HEIGHT - Loupe.HIGH),
    )
}

/** What is under a finger, larger, with a frame about what it chooses. */
internal fun DrawScope.loupe(image: ImageBitmap, stage: Stage, under: Under) {
    if (stage.width <= 0) return
    val loupe = loupeAt(stage, under.x.coerceIn(0, Framebuffer.WIDTH - 1), under.y.coerceIn(0, Framebuffer.HEIGHT - 1))
    val at = Offset(loupe.left.toFloat(), loupe.top.toFloat())
    val size = Size(loupe.width.toFloat(), loupe.height.toFloat())
    drawImage(
        image, IntOffset(loupe.fromX, loupe.fromY), IntSize(Loupe.WIDE, Loupe.HIGH), IntOffset(loupe.left, loupe.top), IntSize(loupe.width, loupe.height),
        filterQuality = FilterQuality.None,
    )
    val across = size.width / Loupe.WIDE
    val down = size.height / Loupe.HIGH
    val line = (across / 2).roundToInt().coerceAtLeast(2).toFloat()
    under.choice?.area?.let { area ->
        clipRect(at.x, at.y, at.x + size.width, at.y + size.height) {
            drawRect(
                CHOSEN, at + Offset((area.left - loupe.fromX) * across, (area.top - loupe.fromY) * down),
                Size((area.right + 1 - area.left) * across, (area.bottom + 1 - area.top) * down), style = Stroke(2 * line),
            )
        }
    }
    drawRect(Color.White, at, size, style = Stroke(line))
}

private val CHOSEN = Color(0xFFFFC107)
