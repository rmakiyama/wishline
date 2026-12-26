package com.rmakiyama.wishline.feature.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.rmakiyama.wishline.core.ui.component.BingoCell
import com.rmakiyama.wishline.core.ui.component.BingoCellList
import com.rmakiyama.wishline.core.ui.component.BingoCellState
import com.rmakiyama.wishline.core.ui.component.BingoGrid
import com.rmakiyama.wishline.core.ui.component.BingoLineLook
import com.rmakiyama.wishline.core.ui.component.CardFlipButton
import com.rmakiyama.wishline.core.ui.component.CardFrame
import com.rmakiyama.wishline.core.ui.component.cardLabelText
import com.rmakiyama.wishline.core.ui.icon.WlIcons
import com.rmakiyama.wishline.core.ui.text.toDateText
import com.rmakiyama.wishline.designsystem.theme.WlTheme
import com.rmakiyama.wishline.domain.BingoCard
import com.rmakiyama.wishline.domain.BingoSlot
import com.rmakiyama.wishline.domain.SlotStatus
import com.rmakiyama.wishline.domain.WishStatus
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun BingoCardPage(
    card: BingoCard,
    isFlipped: Boolean,
    onFlip: () -> Unit,
    onSlotClick: (BingoSlot) -> Unit,
    onCloseClick: () -> Unit,
    onEditLabelClick: () -> Unit,
    modifier: Modifier = Modifier,
    cellModifier: (position: Int) -> Modifier = { Modifier },
    lineLook: (positions: List<Int>) -> BingoLineLook = { BingoLineLook() },
) {
    // Sorted so that index equals position: the grid's lines and cell taps both address cells by position.
    val slots = remember(card) { card.slots.sortedBy { it.position } }
    val cells = remember(slots) { slots.map(BingoSlot::toCell) }
    CardFrame(modifier = modifier.fillMaxSize()) {
        CardHeader(
            card = card,
            onFlip = onFlip,
            onCloseClick = onCloseClick,
            onEditLabelClick = onEditLabelClick,
        )
        if (isFlipped) {
            BingoCellList(
                cells = cells,
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                onCellClick = { position -> onSlotClick(slots[position]) },
            )
        } else {
            val completedLines = remember(card) { card.completedLines().map { it.positions } }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentAlignment = Alignment.Center,
            ) {
                // Square, and shrinks by height when the page is shorter than it is wide.
                BingoGrid(
                    cells = cells,
                    completedLines = completedLines,
                    modifier = Modifier.aspectRatio(1f),
                    cellModifier = cellModifier,
                    lineLook = lineLook,
                    onCellClick = { position -> onSlotClick(slots[position]) },
                )
            }
        }
    }
}

@Composable
private fun CardHeader(
    card: BingoCard,
    onFlip: () -> Unit,
    onCloseClick: () -> Unit,
    onEditLabelClick: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(WlTheme.spacing.xs),
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(top = WlTheme.spacing.s),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = cardLabelText(card.label, card.number),
                style = WlTheme.typography.titleMedium,
                color = WlTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = stringResource(Res.string.home_card_since, card.createdAt.toDateText()),
                style = WlTheme.typography.bodySmall,
                color = WlTheme.colorScheme.onSurfaceVariant,
            )
        }
        CardMenu(onCloseClick = onCloseClick, onEditLabelClick = onEditLabelClick)
        CardFlipButton(onClick = onFlip)
    }
}

@Composable
private fun CardMenu(onCloseClick: () -> Unit, onEditLabelClick: () -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { expanded = true }) {
            Icon(
                WlIcons.More,
                contentDescription = stringResource(Res.string.home_card_menu),
                tint = WlTheme.colorScheme.onSurfaceVariant,
            )
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            DropdownMenuItem(
                text = { Text(stringResource(Res.string.home_menu_edit_label)) },
                onClick = {
                    expanded = false
                    onEditLabelClick()
                },
            )
            DropdownMenuItem(
                text = { Text(stringResource(Res.string.home_menu_close)) },
                onClick = {
                    expanded = false
                    onCloseClick()
                },
            )
        }
    }
}

private fun BingoSlot.toCell(): BingoCell {
    val status = status
    return BingoCell(
        title = wish.title,
        state = when {
            status is SlotStatus.Marked -> BingoCellState.Marked(status.at)
            wish.status is WishStatus.Someday -> BingoCellState.Someday
            else -> BingoCellState.Unmarked
        },
    )
}
