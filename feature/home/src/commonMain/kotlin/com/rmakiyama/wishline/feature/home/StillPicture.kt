package com.rmakiyama.wishline.feature.home

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.GraphicsContext
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.unit.IntSize
import kotlin.math.roundToInt

/**
 * Swaps what [modifier] is put on for a single picture of it while it moves. Text, shapes and shadows
 * that are tilted each need their own way of being drawn, and iOS prepares those the first time they
 * are, which stops the screen in the middle of the animation.
 */
internal class StillPicture(private val graphicsContext: GraphicsContext) {
    private val layer = graphicsContext.createGraphicsLayer()
    private var picture by mutableStateOf<ImageBitmap?>(null)

    val isTaken: Boolean get() = picture != null

    val modifier: Modifier = Modifier.drawWithContent {
        // The screen can be turned in the middle of the animation, and the picture no longer fits then.
        val picture = picture?.takeIf { it.width == size.width.roundToInt() && it.height == size.height.roundToInt() }
        if (picture != null) {
            drawImage(picture)
        } else {
            layer.record { this@drawWithContent.drawContent() }
            drawLayer(layer)
        }
    }

    suspend fun take() {
        // The content is laid out before this is called, but maybe not drawn yet.
        withFrameNanos {}
        if (layer.size != IntSize.Zero) picture = layer.toImageBitmap()
    }

    fun discard() {
        picture = null
    }

    fun release() = graphicsContext.releaseGraphicsLayer(layer)
}
