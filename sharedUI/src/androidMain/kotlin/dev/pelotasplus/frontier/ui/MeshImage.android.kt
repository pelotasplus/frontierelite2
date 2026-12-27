package dev.pelotasplus.frontier.ui

import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Shader
import android.os.Build
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.nativeCanvas
import dev.pelotasplus.frontier.draw.Framebuffer
import dev.pelotasplus.frontier.draw.sharp.Mesh

/** Before that Android leaves out triangles where the graphics card paints. */
actual val canDrawMeshes = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q

internal actual fun DrawScope.drawMesh(mesh: Mesh, argb: IntArray, stage: Stage) {
    if (mesh.count == 0) return
    val canvas = drawContext.canvas.nativeCanvas
    val sheet = uploadPixels(mesh.sheet.colours(argb), mesh.sheet.wide, mesh.sheet.high).asAndroidBitmap()
    val paint = Paint().apply {
        shader = BitmapShader(sheet, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
        isAntiAlias = false
        isFilterBitmap = false
    }
    canvas.save()
    try {
        canvas.translate(stage.left.toFloat(), stage.top.toFloat())
        canvas.scale(stage.width / Framebuffer.WIDTH.toFloat(), stage.height / Framebuffer.HEIGHT.toFloat())
        canvas.drawVertices(Canvas.VertexMode.TRIANGLES, mesh.places.size, mesh.places, 0, mesh.sheetPlaces, 0, mesh.colours(argb), 0, null, 0, 0, paint)
    } finally {
        canvas.restore()
    }
}
