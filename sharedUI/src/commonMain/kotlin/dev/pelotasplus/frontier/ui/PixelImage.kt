package dev.pelotasplus.frontier.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity

/** Every pixel is opaque or 0. */
expect fun uploadPixels(argb: IntArray, width: Int, height: Int): ImageBitmap

/** A picture [scale] times its size, each pixel a sharp square. */
@Composable
fun PixelImage(argb: IntArray, width: Int, height: Int, scale: Int, description: String, modifier: Modifier = Modifier) {
    val image = remember(argb) { uploadPixels(argb, width, height) }
    val size = with(LocalDensity.current) { (width * scale).toDp() to (height * scale).toDp() }
    Image(image, description, modifier.size(size.first, size.second), contentScale = ContentScale.FillBounds, filterQuality = FilterQuality.None)
}
