package dev.pelotasplus.frontier.ui

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import dev.pelotasplus.frontier.draw.Framebuffer
import dev.pelotasplus.frontier.draw.sharp.Mesh
import dev.pelotasplus.frontier.draw.sharp.Sheet
import dev.pelotasplus.frontier.screens.Shown

/** Whether this machine has a graphics card, or what stands for one, that takes triangles with a picture on them. */
expect val canDrawMeshes: Boolean

/**
 * The [mesh] in the colours [argb], where the [stage] has the points of the original: one call, none where there is nothing. Nothing is smoothed. A plain triangle
 * has its colour from its corners and white from the sheet, one with a picture the other way around: so one call keeps the order.
 */
internal expect fun DrawScope.drawMesh(mesh: Mesh, argb: IntArray, stage: Stage)

internal const val WHITE = -1

/** One for each corner. */
internal fun Mesh.colours(argb: IntArray) = IntArray(count) { if (isPlain(it)) argb[shades[it].toInt() and 0xFF] else WHITE }

internal fun Sheet.colours(argb: IntArray) = IntArray(wide * high) { if (it % wide < Sheet.WHITE && it / wide < Sheet.WHITE) WHITE else argb[shades[it].toInt() and 0xFF] }

/** What the window shows of a pass, made once for it: the original's picture, or what lies under and over the sharp one. */
internal class Seen(shown: Shown) {
    private val argb = shown.palette.argb()
    private val sharp = shown.sharp

    /** The original's picture, for the loupe too. */
    val image by lazy(LazyThreadSafetyMode.NONE) { picture { argb[shown.pixels[it].toInt() and 0xFF] } }
    private val under = sharp?.under?.let { under -> picture { if (it < Framebuffer.VIEW) argb[under[it].toInt() and 0xFF] else 0 } }
    private val over = sharp?.let { sharp -> picture { if (it >= Framebuffer.VIEW || sharp.over[it]) argb[shown.pixels[it].toInt() and 0xFF] else 0 } }

    private fun picture(colour: (Int) -> Int) = uploadPixels(IntArray(Framebuffer.WIDTH * Framebuffer.HEIGHT, colour), Framebuffer.WIDTH, Framebuffer.HEIGHT)

    fun DrawScope.draw(stage: Stage) {
        if (sharp == null || over == null) return whole(image, stage)
        val left = stage.left.toFloat()
        val top = stage.top.toFloat()
        if (under == null) drawRect(Color(argb[sharp.behind]), Offset(left, top), Size(stage.width.toFloat(), stage.height.toFloat())) else whole(under, stage)
        clipRect(left, top, left + stage.width, top + stage.height) { drawMesh(sharp.mesh, argb, stage) }
        whole(over, stage)
    }

    private fun DrawScope.whole(image: ImageBitmap, stage: Stage) =
        drawImage(image, dstOffset = IntOffset(stage.left, stage.top), dstSize = IntSize(stage.width, stage.height), filterQuality = FilterQuality.None)
}
