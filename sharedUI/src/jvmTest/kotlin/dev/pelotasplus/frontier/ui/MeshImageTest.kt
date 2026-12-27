package dev.pelotasplus.frontier.ui

import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.skiaCanvas
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import dev.pelotasplus.frontier.draw.sharp.Mesh
import dev.pelotasplus.frontier.draw.sharp.Sheet
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class MeshImageTest {
    /** When the graphics card refuses, what is painted afterwards must not lie elsewhere. */
    @Test fun aMeshThatIsRefusedLeavesTheCanvasAsItWas() {
        val sheet = Sheet::class.java.constructors.first { it.parameterCount == 3 }.newInstance(512, 4, ByteArray(2048))
        // Seven numbers are no corners.
        val mesh = Mesh::class.java.constructors.first { it.parameterCount == 4 }.newInstance(FloatArray(7), ByteArray(3), FloatArray(6), sheet) as Mesh
        val canvas = Canvas(ImageBitmap(320, 200))
        val before = canvas.skiaCanvas.saveCount
        CanvasDrawScope().draw(Density(1f), LayoutDirection.Ltr, canvas, Size(320f, 200f)) {
            assertTrue(runCatching { drawMesh(mesh, IntArray(256), Stage(0, 0, 320, 200)) }.isFailure)
        }
        assertEquals(before, canvas.skiaCanvas.saveCount)
    }
}
