package dev.pelotasplus.frontier.ui

import androidx.compose.ui.graphics.asSkiaBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.skiaCanvas
import dev.pelotasplus.frontier.draw.Framebuffer
import dev.pelotasplus.frontier.draw.sharp.Mesh
import org.jetbrains.skia.BlendMode
import org.jetbrains.skia.FilterTileMode
import org.jetbrains.skia.Paint
import org.jetbrains.skia.SamplingMode
import org.jetbrains.skia.VertexMode

actual val canDrawMeshes = true

internal actual fun DrawScope.drawMesh(mesh: Mesh, argb: IntArray, stage: Stage) {
    if (mesh.count == 0) return
    val canvas = drawContext.canvas.skiaCanvas
    // A sheet comes with each pass: Skia keeps what it needs of these until it is painted, and they are not left to the browser to tidy up.
    val bitmap = uploadPixels(mesh.sheet.colours(argb), mesh.sheet.wide, mesh.sheet.high).asSkiaBitmap()
    val shader = bitmap.makeShader(FilterTileMode.CLAMP, FilterTileMode.CLAMP, SamplingMode.DEFAULT)
    val paint = Paint().also {
        it.shader = shader
        it.isAntiAlias = false
    }
    canvas.save()
    canvas.translate(stage.left.toFloat(), stage.top.toFloat())
    canvas.scale(stage.width / Framebuffer.WIDTH.toFloat(), stage.height / Framebuffer.HEIGHT.toFloat())
    canvas.drawVertices(VertexMode.TRIANGLES, mesh.places, mesh.colours(argb), mesh.sheetPlaces, null, BlendMode.MODULATE, paint)
    canvas.restore()
    paint.close()
    shader.close()
    bitmap.close()
}
