package com.rmakiyama.wishline.core.ui.component

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.EaseOutBack
import androidx.compose.animation.core.EaseOutBounce
import androidx.compose.animation.core.EaseOutCubic
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.GraphicsContext
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.offset
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.toSize
import androidx.compose.ui.util.lerp
import com.rmakiyama.wishline.core.ui.Res
import com.rmakiyama.wishline.core.ui.bingo_all
import com.rmakiyama.wishline.core.ui.bingo_column
import com.rmakiyama.wishline.core.ui.bingo_diagonal
import com.rmakiyama.wishline.core.ui.bingo_dismiss
import com.rmakiyama.wishline.core.ui.bingo_lines
import com.rmakiyama.wishline.core.ui.bingo_row
import com.rmakiyama.wishline.designsystem.theme.WlTheme
import org.jetbrains.compose.resources.stringResource
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random

/**
 * The cells of the new lines bounce, a capsule grows over each line, the other cells sink back, and
 * BINGO! drops in under confetti. It then stays until it is dismissed.
 *
 * [lines] are the new ones only, as the positions of their cells. On a full card every cell is part of
 * what is being celebrated, and none of them sinks back.
 *
 * Read off one clock for the same reasons as [CardClosing].
 */
@Stable
class BingoCelebration(internal val lines: List<List<Int>>, internal val isFullCard: Boolean, graphicsContext: GraphicsContext) {
    private val title = StillPicture(graphicsContext)
    private val dimmedAlpha: Float = if (isFullCard) 1f else 0.35f
    private val clock = Animatable(0f)
    private val leaving = Animatable(0f)

    /** From 0 to 1 over [CONFETTI_MILLIS], for each piece to find its place by. */
    internal val confettiProgress: Float get() = progress(CONFETTI_START, CONFETTI_MILLIS)

    /** Which bounce of its line a cell takes. A cell on two new lines goes with the earlier one. */
    private val order: Map<Int, Int> = buildMap {
        lines.forEach { line ->
            line.forEachIndexed { index, position -> put(position, minOf(index, this[position] ?: index)) }
        }
    }

    fun cellModifier(position: Int): Modifier {
        val index = order[position] ?: return Modifier.graphicsLayer { alpha = dimmed }
        return Modifier.graphicsLayer {
            val bounce = EaseOutBack.transform(progress(BOUNCE_START + index * BOUNCE_INTERVAL, BOUNCE_MILLIS))
            val lift = bounce * staying
            scaleX = lerp(1f, 1.1f, lift)
            scaleY = scaleX
            shadowElevation = (6.dp.toPx() * lift).coerceAtLeast(0f)
            shape = CircleShape
        }
    }

    fun lineLook(positions: List<Int>): BingoLineLook {
        if (positions !in lines) return BingoLineLook(alpha = dimmed)
        val drawn = FastOutSlowInEasing.transform(progress(CAPSULE_START, CAPSULE_MILLIS))
        return BingoLineLook(progress = drawn, glow = progress(CAPSULE_START, CAPSULE_MILLIS) * staying)
    }

    internal val titleModifier: Modifier = Modifier.graphicsLayer {
        val fall = progress(TITLE_START, TITLE_MILLIS)
        translationY = lerp(-240.dp.toPx(), 0f, EaseOutBounce.transform(fall))
        rotationZ = lerp(-18f, TITLE_TILT, EaseOutCubic.transform(fall))
        alpha = (fall * 4).coerceIn(if (title.isTaken) BARELY_THERE else 0f, 1f) * staying
    }.then(title.modifier)

    suspend fun play() {
        title.take()
        clock.animateTo(TOTAL_MILLIS.toFloat(), tween(TOTAL_MILLIS, easing = LinearEasing))
        // It stays up until it is dismissed, and the theme can change in the meantime.
        title.discard()
    }

    fun release() = title.release()

    /** Unless [isForced], nothing happens before the title has landed: an early tap may be meant for the card. */
    suspend fun leave(isForced: Boolean): Boolean {
        if (!isForced && clock.value < TITLE_START + TITLE_MILLIS) return false
        leaving.animateTo(1f, tween(LEAVE_MILLIS))
        return true
    }

    private val staying: Float get() = 1f - leaving.value

    private val dimmed: Float get() = lerp(1f, dimmedAlpha, progress(DIM_START, DIM_MILLIS) * staying)

    private fun progress(start: Int, duration: Int): Float = ((clock.value - start) / duration).coerceIn(0f, 1f)
}

/** After the cell just marked has turned round. */
private const val BOUNCE_START = 300
private const val BOUNCE_INTERVAL = 80
private const val BOUNCE_MILLIS = 360
private const val CAPSULE_START = 800
private const val CAPSULE_MILLIS = 400
private const val DIM_START = 1000
private const val DIM_MILLIS = 300
private const val TITLE_START = 1100
private const val TITLE_MILLIS = 600
private const val CONFETTI_START = 1250
private const val CONFETTI_MILLIS = 1500
private const val TOTAL_MILLIS = CONFETTI_START + CONFETTI_MILLIS
private const val LEAVE_MILLIS = 200

/** Too little to see, but enough for the title to be drawn, and what that needs prepared, before it falls. */
private const val BARELY_THERE = 0.004f

private const val TITLE_TILT = -6f

/** Covers the screen, and takes a tap anywhere as the way out. */
@Composable
fun BingoOverlay(
    celebration: BingoCelebration,
    onDismiss: (isForced: Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val currentOnDismiss by rememberUpdatedState(onDismiss)
    val message = bingoMessage(celebration)
    val dismissLabel = stringResource(Res.string.bingo_dismiss)
    val confettiColors = listOf(WlTheme.extendedColors.line, WlTheme.extendedColors.fill, WlTheme.colorScheme.primary)
    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .pointerInput(celebration) { detectTapGestures { currentOnDismiss(false) } }
            .clearAndSetSemantics {
                contentDescription = message
                liveRegion = LiveRegionMode.Polite
                onClick(dismissLabel) {
                    currentOnDismiss(true)
                    true
                }
            },
    ) {
        // Clear of the new line: the title is as tall as two rows of the card. A phone on its side has
        // no room above or below the card's cells, only next to them.
        val isLineAtTop = celebration.lines.all { line -> line.all { it / SIZE < 2 } }
        val isBesideCells = maxWidth > maxHeight * 2.2f
        // Halfway between the cells, which take up about half of the height, and the edge of the screen.
        val center = if (isBesideCells) maxWidth * 0.75f + maxHeight * 0.12f else maxWidth / 2
        val top = maxHeight * if (isBesideCells) 0.3f else if (isLineAtTop) 0.52f else 0.22f
        val room = minOf(center, maxWidth - center) * 2 - 16.dp
        val titleSize = minOf(maxWidth * TITLE_WIDTH_RATIO, maxHeight * 0.25f, room / TITLE_WIDTH_EMS)
        Column(
            modifier = Modifier
                .placeTilted(center, top, room)
                .then(celebration.titleModifier)
                .padding(ShadowReach),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(WlTheme.spacing.s + WlTheme.spacing.xs),
        ) {
            BingoTitle(size = titleSize)
            Text(
                text = message,
                modifier = Modifier
                    .background(WlTheme.extendedColors.onLine, CircleShape)
                    .padding(horizontal = 20.dp, vertical = 8.dp),
                color = WlTheme.extendedColors.line,
                fontSize = 16.sp,
                fontWeight = FontWeight.Black,
                textAlign = TextAlign.Center,
            )
        }
        Spacer(
            Modifier.fillMaxSize().drawBehind {
                drawConfetti(celebration.confettiProgress, origin = Offset(center.toPx(), top.toPx()), confettiColors)
            },
        )
    }
}

/**
 * With its top at [top], or as far above that as it takes for the lower corner of the tilt to fit. The
 * [ShadowReach] around the content does not count.
 */
private fun Modifier.placeTilted(center: Dp, top: Dp, maxWidth: Dp): Modifier = layout { measurable, constraints ->
    val reach = ShadowReach.roundToPx()
    val placeable = measurable.measure(Constraints(maxWidth = maxWidth.roundToPx(), maxHeight = constraints.maxHeight).offset(reach * 2, reach * 2))
    val width = placeable.width - reach * 2
    val height = placeable.height - reach * 2
    val tilt = abs(TITLE_TILT) * PI.toFloat() / 180f
    val overhang = (height * cos(tilt) + width * sin(tilt) - height) / 2
    val lowestTop = constraints.maxHeight - height - overhang
    layout(constraints.maxWidth, constraints.maxHeight) {
        placeable.place(
            x = center.roundToPx() - placeable.width / 2,
            y = minOf(top.toPx(), lowestTop).roundToInt() - reach,
        )
    }
}

/** Kept clear around the title, because a layer that is fading cuts off what is drawn outside it. */
private val ShadowReach = 48.dp

/** [size] stands in for a font size, and ignores the font scale: this is one word that has to fit the screen. */
@Composable
private fun BingoTitle(size: Dp) {
    val color = WlTheme.extendedColors.line
    val edge = WlTheme.extendedColors.onLine
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val fontSize = with(density) { size.toSp() }
    val layout = remember(measurer, fontSize) {
        measurer.measure(
            text = "BINGO!",
            style = TextStyle(fontSize = fontSize, lineHeight = 1.em, fontWeight = FontWeight.Black, letterSpacing = (-0.04).em),
            softWrap = false,
        )
    }
    Spacer(
        Modifier
            .size(with(density) { layout.size.toSize().toDpSize() })
            .drawWithCache {
                val below = Offset(0f, 10.dp.toPx())
                val outline = Stroke(width = 3.dp.toPx())
                val shadow = Shadow(Color.Black.copy(alpha = 0.3f), Offset(0f, 8.dp.toPx()), blurRadius = 40.dp.toPx())
                onDrawBehind {
                    drawText(layout, edge, below, shadow = shadow, drawStyle = Fill)
                    drawText(layout, edge, below, shadow = Shadow.None, drawStyle = outline)
                    drawText(layout, edge, shadow = Shadow.None, drawStyle = outline)
                    drawText(layout, color, shadow = Shadow.None, drawStyle = Fill)
                }
            },
    )
}

private const val TITLE_WIDTH_RATIO = 88f / 390f

/** How wide the title is for its size, tilt included, in the widest of the system fonts. */
private const val TITLE_WIDTH_EMS = 3.8f

@Composable
private fun bingoMessage(celebration: BingoCelebration): String {
    val line = celebration.lines.singleOrNull()
    return when {
        celebration.isFullCard -> stringResource(Res.string.bingo_all)
        line == null -> stringResource(Res.string.bingo_lines, celebration.lines.size)
        line.isRow() -> stringResource(Res.string.bingo_row, line.first() / SIZE + 1)
        line.isColumn() -> stringResource(Res.string.bingo_column, line.first() + 1)
        else -> stringResource(Res.string.bingo_diagonal)
    }
}

private fun List<Int>.isRow(): Boolean = map { it / SIZE }.distinct().size == 1

private fun List<Int>.isColumn(): Boolean = map { it % SIZE }.distinct().size == 1

/** Burst from behind the title, slow down, and fall while they fade. Distances are in screen widths. */
private class ConfettiPiece(random: Random, val colorIndex: Int) {
    private val angle = random.nextFloat() * 2 * PI.toFloat()
    private val distance = 0.25f + random.nextFloat() * 0.65f
    private val fall = 0.2f + random.nextFloat() * 0.5f
    private val spin = (random.nextFloat() - 0.5f) * 900f
    val isRound = random.nextInt(4) == 0
    val width = (6 + random.nextInt(6)).dp
    val height = if (isRound) width else (10 + random.nextInt(7)).dp

    fun offsetAt(progress: Float): Offset {
        val out = EaseOutCubic.transform(progress) * distance
        return Offset(cos(angle) * out, sin(angle) * out + fall * progress * progress)
    }

    fun rotationAt(progress: Float): Float = spin * EaseOutCubic.transform(progress)
}

private val Confetti = Random(25).let { random -> List(54) { ConfettiPiece(random, colorIndex = it % 3) } }

private fun DrawScope.drawConfetti(progress: Float, origin: Offset, colors: List<Color>) {
    if (progress <= 0f || progress >= 1f) return
    val alpha = ((1f - progress) / 0.35f).coerceAtMost(1f)
    Confetti.forEach { piece ->
        val center = origin + piece.offsetAt(progress) * size.width
        val pieceSize = Size(piece.width.toPx(), piece.height.toPx())
        val color = colors[piece.colorIndex]
        if (piece.isRound) {
            drawCircle(color, radius = pieceSize.width / 2, center = center, alpha = alpha)
        } else {
            rotate(piece.rotationAt(progress), pivot = center) {
                drawRect(color, center - Offset(pieceSize.width, pieceSize.height) / 2f, pieceSize, alpha)
            }
        }
    }
}
