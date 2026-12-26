package com.rmakiyama.wishline.feature.archive

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.rmakiyama.wishline.core.ui.component.BingoCell
import com.rmakiyama.wishline.core.ui.component.BingoCellList
import com.rmakiyama.wishline.core.ui.component.BingoCellState
import com.rmakiyama.wishline.core.ui.component.BingoGrid
import com.rmakiyama.wishline.core.ui.component.CardFlipButton
import com.rmakiyama.wishline.core.ui.component.CardFrame
import com.rmakiyama.wishline.core.ui.component.EditLabelDialog
import com.rmakiyama.wishline.core.ui.component.cardLabelText
import com.rmakiyama.wishline.core.ui.icon.WlIcons
import com.rmakiyama.wishline.designsystem.component.WlAppBar
import com.rmakiyama.wishline.designsystem.theme.WlTheme
import com.rmakiyama.wishline.domain.BingoCard
import com.rmakiyama.wishline.domain.BingoCardId
import com.rmakiyama.wishline.domain.BingoSlot
import com.rmakiyama.wishline.domain.SlotStatus
import com.rmakiyama.wishline.domain.WishStatus
import dev.zacsweers.metrox.viewmodel.assistedMetroViewModel
import org.jetbrains.compose.resources.stringResource

@Composable
fun ArchiveDetailScreen(
    cardId: BingoCardId,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: ArchiveDetailViewModel =
        assistedMetroViewModel<ArchiveDetailViewModel, ArchiveDetailViewModel.Factory> { create(cardId) },
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    ArchiveDetailScreen(
        uiState = uiState,
        onBack = onBack,
        onFlip = viewModel::onFlip,
        onEditLabelClick = viewModel::onEditLabelClick,
        modifier = modifier,
    )

    val card = uiState.card
    val labelInput = uiState.labelInput
    if (card != null && labelInput != null) {
        EditLabelDialog(
            input = labelInput,
            cardNumber = card.number,
            onInputChange = viewModel::onLabelInputChange,
            onSave = viewModel::onSaveLabel,
            onDismiss = viewModel::onDismissLabelDialog,
        )
    }
}

@Composable
private fun ArchiveDetailScreen(
    uiState: ArchiveDetailUiState,
    onBack: () -> Unit,
    onFlip: () -> Unit,
    onEditLabelClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val card = uiState.card
    Scaffold(
        topBar = {
            WlAppBar(
                title = stringResource(Res.string.archive_title),
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(WlIcons.Back, contentDescription = stringResource(Res.string.archive_detail_back))
                    }
                },
                actions = { if (card != null) DetailMenu(onEditLabelClick = onEditLabelClick) },
            )
        },
        modifier = modifier,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
    ) { paddingValues ->
        val contentModifier = Modifier
            .fillMaxSize()
            .padding(paddingValues)
        if (card == null) {
            Box(contentModifier)
        } else {
            ClosedCard(
                card = card,
                isFlipped = uiState.isFlipped,
                onFlip = onFlip,
                modifier = contentModifier,
            )
        }
    }
}

@Composable
private fun DetailMenu(onEditLabelClick: () -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { expanded = true }) {
            Icon(
                WlIcons.More,
                contentDescription = stringResource(Res.string.archive_detail_menu),
                tint = WlTheme.colorScheme.onSurfaceVariant,
            )
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            DropdownMenuItem(
                text = { Text(stringResource(Res.string.archive_detail_edit_label)) },
                onClick = {
                    expanded = false
                    onEditLabelClick()
                },
            )
        }
    }
}

@Composable
private fun Summary(card: BingoCard, modifier: Modifier = Modifier) {
    val lineCount = remember(card) { card.completedLines().size }
    val facts = listOfNotNull(
        card.periodText(),
        stringResource(Res.string.archive_day_count, card.dayCount()),
        if (lineCount > 0) stringResource(Res.string.archive_bingo_count, lineCount) else null,
        stringResource(Res.string.archive_done_count, card.markedPositions.size),
    )
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(start = WlTheme.spacing.l, end = WlTheme.spacing.l, bottom = WlTheme.spacing.m),
        verticalArrangement = Arrangement.spacedBy(WlTheme.spacing.xs),
    ) {
        Text(
            text = cardLabelText(card.label, card.number),
            style = WlTheme.typography.headlineMedium,
            fontWeight = FontWeight.Black,
            color = WlTheme.colorScheme.onSurface,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            text = facts.joinToString(separator = " · "),
            style = WlTheme.typography.bodyMedium,
            color = WlTheme.colorScheme.onSurfaceVariant,
        )
    }
}

private val GridMaxWidth = 400.dp

@Composable
private fun ClosedCard(
    card: BingoCard,
    isFlipped: Boolean,
    onFlip: () -> Unit,
    modifier: Modifier = Modifier,
) {
    // Sorted so that index equals position, which is how the grid's lines address cells.
    val cells = remember(card) { card.slots.sortedBy { it.position }.map(BingoSlot::toCell) }
    val frameModifier = Modifier.padding(
        start = WlTheme.spacing.m,
        end = WlTheme.spacing.m,
        bottom = WlTheme.spacing.m,
    )
    if (isFlipped) {
        Column(modifier = modifier) {
            Summary(card = card)
            CardFrame(modifier = frameModifier.weight(1f, fill = false)) {
                ClosedCardHeader(onFlip = onFlip)
                BingoCellList(cells = cells, modifier = Modifier.weight(1f, fill = false))
            }
        }
    } else {
        val completedLines = remember(card) { card.completedLines().map { it.positions } }
        // Scrolls rather than shrinks to fit: a cell cannot be tapped open, so its title has to be
        // readable here even when the screen is short.
        Column(modifier = modifier.verticalScroll(rememberScrollState())) {
            Summary(card = card)
            CardFrame(modifier = frameModifier) {
                ClosedCardHeader(onFlip = onFlip)
                BingoGrid(
                    cells = cells,
                    completedLines = completedLines,
                    modifier = Modifier
                        .align(Alignment.CenterHorizontally)
                        .widthIn(max = GridMaxWidth)
                        .aspectRatio(1f),
                )
            }
        }
    }
}

@Composable
private fun ClosedCardHeader(onFlip: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = stringResource(Res.string.archive_detail_as_closed),
            style = WlTheme.typography.labelMedium,
            color = WlTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(start = WlTheme.spacing.xs),
        )
        CardFlipButton(onClick = onFlip)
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
