package dev.pelotasplus.frontier.ui

import androidx.compose.ui.input.pointer.PointerIcon
import java.awt.GraphicsEnvironment
import java.awt.Point
import java.awt.Toolkit
import java.awt.image.BufferedImage

internal actual val NO_POINTER: PointerIcon by lazy {
    if (GraphicsEnvironment.isHeadless()) PointerIcon.Default
    else PointerIcon(Toolkit.getDefaultToolkit().createCustomCursor(BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB), Point(), "none"))
}
