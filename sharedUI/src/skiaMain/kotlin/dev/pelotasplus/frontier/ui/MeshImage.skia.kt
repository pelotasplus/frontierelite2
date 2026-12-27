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
import org.jetbrains.skia.impl.use

actual val canDrawMeshes = true

internal actual fun DrawScope.drawMesh(mesh: Mesh, argb: IntArray, stage: Stage) {
    if (mesh.count == 0) return
    val canvas = drawContext.canvas.skiaCanvas
    // A sheet comes with each pass: Skia keeps what it needs of these until it is painted, and they are not left to the browser to tidy up.
    val bitmap = uploadPixels(mesh.sheet.colours(argb), mesh.sheet.wide, mesh.sheet.high).asSkiaBitmap()
    try {
        bitmap.makeShader(FilterTileMode.CLAMP, FilterTileMode.CLAMP, SamplingMode.DEFAULT).use { shader ->
            Paint().use { paint ->
                paint.shader = shader
                paint.isAntiAlias = false
                canvas.save()
                try {
                    canvas.translate(stage.left.toFloat(), stage.top.toFloat())
                    canvas.scale(stage.width / Framebuffer.WIDTH.toFloat(), stage.height / Framebuffer.HEIGHT.toFloat())
                    canvas.drawVertices(VertexMode.TRIANGLES, mesh.places, mesh.colours(argb), mesh.sheetPlaces, null, BlendMode.MODULATE, paint)
                } finally {
                    canvas.restore()
                }
            }
        }
    } finally {
        bitmap.close()
    }
}
