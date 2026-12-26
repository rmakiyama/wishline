package com.rmakiyama.wishline.feature.archive

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.rmakiyama.wishline.core.ui.component.BingoThumbnail
import com.rmakiyama.wishline.core.ui.component.cardLabelText
import com.rmakiyama.wishline.core.ui.component.dashedOutline
import com.rmakiyama.wishline.designsystem.component.WlAppBar
import com.rmakiyama.wishline.designsystem.theme.WlTheme
import com.rmakiyama.wishline.domain.BingoCard
import com.rmakiyama.wishline.domain.BingoCardId
import dev.zacsweers.metrox.viewmodel.metroViewModel
import org.jetbrains.compose.resources.stringResource

@Composable
fun ArchiveScreen(
    onCardClick: (BingoCardId) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: ArchiveViewModel = metroViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    ArchiveScreen(uiState = uiState, onCardClick = onCardClick, modifier = modifier)
}

@Composable
private fun ArchiveScreen(
    uiState: ArchiveUiState,
    onCardClick: (BingoCardId) -> Unit,
    modifier: Modifier = Modifier,
) {
    Scaffold(
        topBar = {
            WlAppBar(title = stringResource(Res.string.archive_title))
        },
        modifier = modifier,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
    ) { paddingValues ->
        val contentModifier = Modifier
            .fillMaxSize()
            .padding(paddingValues)
        when {
            !uiState.isLoaded -> Box(contentModifier)
            uiState.cards.isEmpty() -> EmptyMessage(contentModifier)
            else -> CardCollection(cards = uiState.cards, onCardClick = onCardClick, modifier = contentModifier)
        }
    }
}

@Composable
private fun EmptyMessage(modifier: Modifier = Modifier) {
    Box(modifier = modifier.padding(horizontal = WlTheme.spacing.l), contentAlignment = Alignment.Center) {
        Text(
            text = stringResource(Res.string.archive_empty),
            style = WlTheme.typography.bodyLarge,
            color = WlTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
    }
}

private const val COLUMNS = 2
private val TileShape = RoundedCornerShape(20.dp)

@Composable
private fun CardCollection(
    cards: List<BingoCard>,
    onCardClick: (BingoCardId) -> Unit,
    modifier: Modifier = Modifier,
) {
    val gap = WlTheme.spacing.s + WlTheme.spacing.xs
    val rows = remember(cards) { cards.chunked(COLUMNS) }
    LazyColumn(
        modifier = modifier,
        contentPadding = PaddingValues(
            start = WlTheme.spacing.m,
            top = WlTheme.spacing.xs,
            end = WlTheme.spacing.m,
            bottom = WlTheme.spacing.m,
        ),
        verticalArrangement = Arrangement.spacedBy(gap),
    ) {
        items(rows) { row ->
            // Rows rather than a lazy grid, which cannot stretch the vacant place to its neighbour's height.
            Row(
                modifier = Modifier.height(IntrinsicSize.Min),
                horizontalArrangement = Arrangement.spacedBy(gap),
            ) {
                val tileModifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                row.forEach { card -> CardTile(card, onClick = { onCardClick(card.id) }, tileModifier) }
                repeat(COLUMNS - row.size) { VacantPlace(tileModifier) }
            }
        }
    }
}

@Composable
private fun CardTile(card: BingoCard, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val colors = WlTheme.colorScheme
    val extended = WlTheme.extendedColors
    val lines = remember(card) { card.completedLines().map { it.positions } }
    val marked = remember(card) { card.markedPositions }
    val allDone = card.isFullyMarked
    val subColor = if (allDone) extended.onLine else colors.onSurfaceVariant
    Column(
        modifier = modifier
            .clip(TileShape)
            .background(if (allDone) extended.line else colors.surfaceContainerLow)
            .clickable(onClick = onClick)
            .padding(WlTheme.spacing.m),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        BingoThumbnail(
            markedPositions = marked,
            completedLines = lines,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = WlTheme.spacing.s),
        )
        Text(
            text = cardLabelText(card.label, card.number),
            style = WlTheme.typography.titleSmall,
            fontWeight = FontWeight.Black,
            color = if (allDone) extended.onLine else colors.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = WlTheme.spacing.s + WlTheme.spacing.xs),
        )
        Text(
            text = card.periodText(),
            style = WlTheme.typography.labelSmall,
            fontWeight = FontWeight.Normal,
            color = subColor,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = 2.dp),
        )
        Text(
            text = when {
                allDone -> stringResource(Res.string.archive_all_done)
                lines.isNotEmpty() -> stringResource(Res.string.archive_bingo_count, lines.size)
                else -> stringResource(Res.string.archive_done_count, marked.size)
            },
            style = WlTheme.typography.labelMedium,
            fontWeight = FontWeight.Bold,
            color = subColor,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = 6.dp),
        )
    }
}

@Composable
private fun VacantPlace(modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .dashedOutline(TileShape, WlTheme.colorScheme.outlineVariant)
            .padding(WlTheme.spacing.m),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = stringResource(Res.string.archive_vacant_place),
            style = WlTheme.typography.bodySmall,
            color = WlTheme.colorScheme.outline,
            textAlign = TextAlign.Center,
        )
    }
}
