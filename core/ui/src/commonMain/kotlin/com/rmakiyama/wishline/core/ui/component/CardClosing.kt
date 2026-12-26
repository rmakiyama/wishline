package com.rmakiyama.wishline.core.ui.component

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.EaseInCubic
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Stable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp

/**
 * The marked cells of a closed card sink one after another, then the card shrinks away. It stays gone
 * afterwards, for whatever takes over from it.
 *
 * Every part is read off one clock, so the whole effect scales with the system's animation speed and
 * is simply over when animations are turned off.
 */
@Stable
class CardClosing(markedPositions: Set<Int>) {
    private val clock = Animatable(0f)
    private val order: Map<Int, Int> = markedPositions.sorted().withIndex().associate { (index, position) -> position to index }

    /** Closer together the more there are, so that a full card does not keep anyone waiting. */
    private val sinkInterval: Int = if (order.isEmpty()) 0 else (SINK_SPREAD_MILLIS / order.size).coerceAtMost(SINK_MAX_INTERVAL_MILLIS)
    private val shrinkStart: Int = if (order.isEmpty()) 0 else (order.size - 1) * sinkInterval + SINK_MILLIS

    fun cellModifier(position: Int): Modifier {
        val index = order[position] ?: return Modifier
        return Modifier.graphicsLayer {
            val sunk = FastOutSlowInEasing.transform(progress(index * sinkInterval, SINK_MILLIS))
            scaleX = lerp(1f, 0.82f, sunk)
            scaleY = scaleX
            translationY = 4.dp.toPx() * sunk
            alpha = lerp(1f, 0.4f, sunk)
        }
    }

    private val shrunk: Float get() = EaseInCubic.transform(progress(shrinkStart, SHRINK_MILLIS))

    val cardModifier: Modifier = Modifier.graphicsLayer {
        scaleX = lerp(1f, 0.6f, shrunk)
        scaleY = scaleX
        alpha = 1f - shrunk
    }

    /** For what stands around the card and goes away with it. */
    val surroundingsModifier: Modifier = Modifier.graphicsLayer { alpha = 1f - shrunk }

    suspend fun play() {
        val total = shrinkStart + SHRINK_MILLIS
        clock.animateTo(total.toFloat(), tween(total, easing = LinearEasing))
    }

    private fun progress(start: Int, duration: Int): Float = ((clock.value - start) / duration).coerceIn(0f, 1f)
}

private const val SINK_SPREAD_MILLIS = 900
private const val SINK_MAX_INTERVAL_MILLIS = 90
private const val SINK_MILLIS = 240
private const val SHRINK_MILLIS = 360
