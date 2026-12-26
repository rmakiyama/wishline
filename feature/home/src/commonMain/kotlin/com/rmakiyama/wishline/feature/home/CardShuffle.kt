package com.rmakiyama.wishline.feature.home

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.EaseOutBack
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.GraphicsContext
import androidx.compose.ui.graphics.GraphicsLayerScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.util.lerp
import com.rmakiyama.wishline.domain.BingoCard
import com.rmakiyama.wishline.domain.UnassignedWish
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

/**
 * The next card turns over into the card it became, and the cells pop in one after another.
 *
 * Every part is read off one clock, so the whole effect scales with the system's animation speed and
 * is simply over when animations are turned off.
 */
@Stable
internal class CardShuffle(graphicsContext: GraphicsContext) {
    private val back = StillPicture(graphicsContext)
    private val front = StillPicture(graphicsContext)

    private val clock = Animatable(0f)

    private val angle: Float get() = lerp(if (back.isTaken) START_DEGREES else 0f, 180f, FastOutSlowInEasing.transform(progress(start = TURN_START_MILLIS, duration = TURN_MILLIS)))

    val backModifier: Modifier = Modifier.graphicsLayer {
        turnTo(angle)
        alpha = if (angle < 90f) 1f else 0f
    }.then(back.modifier)

    /**
     * Starts half a turn behind the back, or its text would come out mirrored. The back hides it until
     * they are edge on, but its picture is drawn from the start, or it would first be drawn in mid-turn.
     */
    val frontModifier: Modifier = Modifier.graphicsLayer {
        turnTo(angle - 180f)
        alpha = if (front.isTaken || angle >= 90f) 1f else 0f
    }.then(front.modifier)

    /** Drawn back on the way, or the edge that swings forward would grow out of the page and be cut off. */
    private fun GraphicsLayerScope.turnTo(degrees: Float) {
        rotationY = degrees
        cameraDistance = size.width * CAMERA_WIDTHS / CAMERA_UNIT_PIXELS
        val drawnBack = abs(sin(degrees * PI.toFloat() / 180f))
        scaleX = 1f - 0.1f * drawnBack
        scaleY = scaleX
    }

    fun cellModifier(position: Int): Modifier = Modifier.graphicsLayer {
        val scale = EaseOutBack.transform(progress(start = POP_START_MILLIS + position * POP_INTERVAL_MILLIS, duration = POP_MILLIS))
        scaleX = scale
        scaleY = scale
    }

    suspend fun play() {
        back.take()
        front.take()
        clock.animateTo(TOTAL_MILLIS.toFloat(), tween(TOTAL_MILLIS, easing = LinearEasing)) {
            // The cells pop in on the card itself.
            if (value >= POP_START_MILLIS) front.discard()
        }
    }

    fun release() {
        back.release()
        front.release()
    }

    private fun progress(start: Int, duration: Int): Float = ((clock.value - start) / duration).coerceIn(0f, 1f)
}

/**
 * The pages around the card are still being refilled at first, and the pictures of its sides are drawn
 * at an angle for the first time. Both take up frames meant for the turn.
 */
private const val TURN_START_MILLIS = 150
private const val TURN_MILLIS = 600
private const val POP_START_MILLIS = TURN_START_MILLIS + TURN_MILLIS
private const val POP_INTERVAL_MILLIS = 40
private const val POP_MILLIS = 320
private const val TOTAL_MILLIS = POP_START_MILLIS + (BingoCard.SLOT_COUNT - 1) * POP_INTERVAL_MILLIS + POP_MILLIS

/** Too little to see, but enough for the picture to be drawn the way a turning one is. */
private const val START_DEGREES = 0.1f

/** How far the camera is, in card widths. Nearer than this, the edge that swings forward leaves the page. */
private const val CAMERA_WIDTHS = 3.5f

/** A camera distance counts in units of this many pixels, whatever the density. */
private const val CAMERA_UNIT_PIXELS = 72f

/**
 * The next card as it looked just before it became [card]. That is [filledCard] when [card] was made
 * from it. A card made of a selection never looked like this, so its wishes are put in the order they
 * were waiting in.
 */
@Composable
internal fun ShuffledCardBack(card: BingoCard, filledCard: NextCardUiState?, modifier: Modifier = Modifier) {
    val uiState = remember(card, filledCard) {
        val wishIds = card.slots.map { it.wish.id }.toSet()
        filledCard?.takeIf { filled -> filled.wishes.map { it.wish.id }.toSet() == wishIds }
            ?: NextCardUiState(
                wishes = card.slots.map { UnassignedWish(it.wish, hasBeenOnCard = false) }.sortedBy { it.wish.createdAt },
                isCreating = true,
            )
    }
    NextCardPage(
        uiState = uiState,
        onInputChange = {},
        onAddWish = {},
        onCreateCard = {},
        onSelectClick = {},
        onWishClick = {},
        modifier = modifier.clearAndSetSemantics {},
    )
}
