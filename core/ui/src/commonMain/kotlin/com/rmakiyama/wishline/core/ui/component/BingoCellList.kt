package com.rmakiyama.wishline.core.ui.component

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import com.rmakiyama.wishline.core.ui.Res
import com.rmakiyama.wishline.core.ui.card_row_someday
import com.rmakiyama.wishline.core.ui.icon.WlIcons
import com.rmakiyama.wishline.core.ui.text.toMonthDayText
import com.rmakiyama.wishline.designsystem.theme.WlTheme
import org.jetbrains.compose.resources.stringResource

/** The back of a card: the cells of a [BingoGrid] as rows, in the same order. */
@Composable
fun BingoCellList(
    cells: List<BingoCell>,
    modifier: Modifier = Modifier,
    onCellClick: ((position: Int) -> Unit)? = null,
) {
    LazyColumn(modifier = modifier) {
        itemsIndexed(cells, key = { position, _ -> position }) { position, cell ->
            CellRow(cell = cell, onClick = onCellClick?.let { { it(position) } })
            HorizontalDivider(color = WlTheme.colorScheme.surfaceContainerHigh)
        }
    }
}

@Composable
private fun CellRow(cell: BingoCell, onClick: (() -> Unit)?) {
    val colors = WlTheme.colorScheme
    val state = cell.state
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(vertical = WlTheme.spacing.xs),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(WlTheme.spacing.s + WlTheme.spacing.xs),
    ) {
        when (state) {
            is BingoCellState.Marked -> Box(
                modifier = Modifier
                    .size(24.dp)
                    .clip(CircleShape)
                    .background(colors.primary),
                contentAlignment = Alignment.Center,
            ) {
                Icon(WlIcons.Check, contentDescription = null, tint = colors.onPrimary, modifier = Modifier.size(16.dp))
            }
            BingoCellState.Someday -> DashedRing(modifier = Modifier.size(24.dp))
            BingoCellState.Unmarked -> Icon(WlIcons.Circle, contentDescription = null, tint = colors.outline)
        }
        Text(
            text = cell.title,
            style = WlTheme.typography.bodyLarge,
            color = when (state) {
                is BingoCellState.Marked -> colors.onSurfaceVariant
                BingoCellState.Someday -> colors.outline
                BingoCellState.Unmarked -> colors.onSurface
            },
            textDecoration = if (state == BingoCellState.Someday) TextDecoration.LineThrough else null,
            modifier = Modifier
                .weight(1f)
                .padding(vertical = WlTheme.spacing.s),
        )
        val trailing = when (state) {
            is BingoCellState.Marked -> state.at.toMonthDayText()
            BingoCellState.Someday -> stringResource(Res.string.card_row_someday)
            BingoCellState.Unmarked -> null
        }
        if (trailing != null) {
            Text(
                text = trailing,
                style = WlTheme.typography.bodySmall,
                color = colors.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun DashedRing(modifier: Modifier = Modifier) {
    val color = WlTheme.colorScheme.outline
    Box(
        modifier = modifier.drawBehind {
            val stroke = 2.dp.toPx()
            drawCircle(
                color = color,
                radius = size.minDimension / 2 - stroke,
                style = Stroke(
                    width = stroke,
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(3.dp.toPx(), 3.dp.toPx())),
                ),
            )
        },
    )
}
