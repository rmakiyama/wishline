package com.rmakiyama.wishline.core.ui.component

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CornerSize
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.lerp
import androidx.compose.ui.geometry.toRect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.lerp
import com.rmakiyama.wishline.core.ui.Res
import com.rmakiyama.wishline.core.ui.card_cell_done_in_line
import com.rmakiyama.wishline.core.ui.wish_sheet_status_done
import com.rmakiyama.wishline.core.ui.wish_sheet_status_planned
import com.rmakiyama.wishline.core.ui.wish_sheet_status_someday
import com.rmakiyama.wishline.designsystem.theme.WlTheme
import org.jetbrains.compose.resources.stringResource
import kotlin.time.Instant

internal const val SIZE = 5

@Immutable
sealed interface BingoCellState {
    data object Unmarked : BingoCellState
    data class Marked(val at: Instant) : BingoCellState
    data object Someday : BingoCellState
}

@Immutable
data class BingoCell(
    val title: String,
    val state: BingoCellState,
)

/**
 * A 5×5 bingo grid. [cells] are in row-major order and [completedLines] list the positions of each
 * completed line; a capsule is drawn under those cells.
 *
 * The rest lets a caller animate the grid. [cellModifier] goes around a whole cell. [lineLook] is read
 * while drawing, so it can change every frame without recomposing.
 */
@Composable
fun BingoGrid(
    cells: List<BingoCell>,
    completedLines: List<List<Int>>,
    modifier: Modifier = Modifier,
    cellModifier: (position: Int) -> Modifier = { Modifier },
    lineLook: (positions: List<Int>) -> BingoLineLook = { BingoLineLook() },
    onCellClick: ((position: Int) -> Unit)? = null,
) {
    require(cells.size == SIZE * SIZE) { "A bingo grid takes ${SIZE * SIZE} cells, was ${cells.size}" }
    val gap = 6.dp
    val lineColor = WlTheme.extendedColors.line
    val rimColor = WlTheme.colorScheme.surface
    BoxWithConstraints(modifier = modifier) {
        val cellSize = (maxWidth - gap * (SIZE - 1)) / SIZE
        Column(
            modifier = Modifier.drawBehind {
                val cell = cellSize.toPx()
                val outset = 5.dp.toPx()
                fun draw(line: List<Int>, progress: Float, reach: Dp, color: Color) =
                    drawCapsule(line, progress, cell, gap.toPx(), outset + reach.toPx(), color)
                // Lit lines last, so that their rim lies over the lines they cross.
                completedLines.map { it to lineLook(it) }.sortedBy { (_, look) -> look.glow }.forEach { (line, look) ->
                    if (look.glow > 0f) {
                        GlowReaches.forEach { draw(line, look.progress, it, lineColor.copy(alpha = GLOW_ALPHA * look.glow)) }
                        draw(line, look.progress, 4.dp, rimColor.copy(alpha = look.glow))
                    }
                    draw(line, look.progress, 0.dp, lineColor.copy(alpha = look.alpha))
                }
            },
            verticalArrangement = Arrangement.spacedBy(gap),
        ) {
            repeat(SIZE) { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
                    repeat(SIZE) { column ->
                        val position = row * SIZE + column
                        BingoCellView(
                            cell = cells[position],
                            inLine = completedLines.any { position in it },
                            modifier = cellModifier(position).size(cellSize),
                            onClick = onCellClick?.let { { it(position) } },
                        )
                    }
                }
            }
        }
    }
}

/** Stacked to fade outwards. A real blur would be redrawn on every frame of the animation. */
private val GlowReaches = (24 downTo 6 step 2).map { it.dp }
private const val GLOW_ALPHA = 0.06f

/**
 * How the capsule of a completed line is drawn. [progress] is how much of it there is, from its first
 * cell on, and [glow] how strongly it is lit. All from 0 to 1.
 */
@Immutable
data class BingoLineLook(val progress: Float = 1f, val glow: Float = 0f, val alpha: Float = 1f)

/** A [BingoGrid] too small for titles: only the marks and the completed lines are drawn. Square. */
@Composable
fun BingoThumbnail(
    markedPositions: Set<Int>,
    completedLines: List<List<Int>>,
    modifier: Modifier = Modifier,
) {
    val markedColor = WlTheme.extendedColors.fill
    val unmarkedColor = WlTheme.colorScheme.surfaceContainerHigh
    val lineColor = WlTheme.extendedColors.line
    Canvas(modifier = modifier.aspectRatio(1f)) {
        val gap = 3.dp.toPx()
        val cellSize = (size.width - gap * (SIZE - 1)) / SIZE
        completedLines.forEach { drawCapsule(it, progress = 1f, cellSize, gap, outset = 2.dp.toPx(), lineColor) }
        repeat(SIZE * SIZE) { position ->
            val marked = position in markedPositions
            drawRoundRect(
                color = if (marked) markedColor else unmarkedColor,
                topLeft = Offset(position % SIZE * (cellSize + gap), position / SIZE * (cellSize + gap)),
                size = Size(cellSize, cellSize),
                cornerRadius = CornerRadius(if (marked) cellSize / 2 else 3.dp.toPx()),
            )
        }
    }
}

/** [outset] is how far the capsule reaches beyond its cells. */
private fun DrawScope.drawCapsule(
    positions: List<Int>,
    progress: Float,
    cellSize: Float,
    gap: Float,
    outset: Float,
    color: Color,
) {
    if (progress <= 0f) return
    fun center(position: Int) = Offset(position % SIZE + 0.5f, position / SIZE + 0.5f) * (cellSize + gap) -
        Offset(gap, gap) / 2f
    val start = center(positions.first())
    drawLine(
        color = color,
        start = start,
        end = lerp(start, center(positions.last()), progress),
        strokeWidth = cellSize + outset * 2,
        cap = StrokeCap.Round,
    )
}

private const val MORPH_MILLIS = 300

/** From a rounded square at 0 to a circle at 1. */
private data class CellShape(val corner: CornerSize, val roundness: Float) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val radius = lerp(corner.toPx(size, density), size.minDimension / 2, roundness)
        return Outline.Rounded(RoundRect(size.toRect(), CornerRadius(radius)))
    }
}

@Composable
private fun BingoCellView(
    cell: BingoCell,
    inLine: Boolean,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
) {
    val colors = WlTheme.colorScheme
    val extended = WlTheme.extendedColors
    val roundness by animateFloatAsState(
        targetValue = if (cell.state is BingoCellState.Marked) 1f else 0f,
        animationSpec = tween(MORPH_MILLIS),
    )
    val background by animateColorAsState(
        targetValue = when (cell.state) {
            BingoCellState.Unmarked -> colors.surfaceContainerHigh
            is BingoCellState.Marked -> extended.fill
            BingoCellState.Someday -> colors.surfaceContainerLowest
        },
        animationSpec = tween(MORPH_MILLIS),
    )
    val contentColor by animateColorAsState(
        targetValue = when (cell.state) {
            BingoCellState.Unmarked -> colors.onSurfaceVariant
            is BingoCellState.Marked -> extended.onFill
            BingoCellState.Someday -> colors.outline
        },
        animationSpec = tween(MORPH_MILLIS),
    )
    val shape = CellShape(corner = WlTheme.shapes.medium.topStart, roundness = roundness)
    val dashColor = colors.outlineVariant
    val stateText = stringResource(
        when (cell.state) {
            BingoCellState.Unmarked -> Res.string.wish_sheet_status_planned
            is BingoCellState.Marked -> if (inLine) Res.string.card_cell_done_in_line else Res.string.wish_sheet_status_done
            BingoCellState.Someday -> Res.string.wish_sheet_status_someday
        },
    )
    Box(
        modifier = modifier
            .semantics(mergeDescendants = true) { stateDescription = stateText }
            .clip(shape)
            .background(background)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .then(
                if (cell.state == BingoCellState.Someday) Modifier.dashedOutline(shape, dashColor) else Modifier,
            )
            .padding(4.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = cell.title,
            color = contentColor,
            fontSize = 10.sp,
            lineHeight = 12.5.sp,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
            maxLines = 3,
            overflow = TextOverflow.Ellipsis,
            textDecoration = if (cell.state == BingoCellState.Someday) TextDecoration.LineThrough else null,
        )
    }
}
