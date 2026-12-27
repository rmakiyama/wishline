package com.rmakiyama.wishline.feature.pool

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalGraphicsContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.rmakiyama.wishline.core.ui.component.BingoCelebration
import com.rmakiyama.wishline.core.ui.component.BingoCell
import com.rmakiyama.wishline.core.ui.component.BingoCellState
import com.rmakiyama.wishline.core.ui.component.BingoGrid
import com.rmakiyama.wishline.core.ui.component.BingoLineLook
import com.rmakiyama.wishline.core.ui.component.BingoOverlay
import com.rmakiyama.wishline.core.ui.component.CardClosing
import com.rmakiyama.wishline.core.ui.component.CardFrame
import com.rmakiyama.wishline.core.ui.component.cardLabelText
import com.rmakiyama.wishline.core.ui.component.inert
import com.rmakiyama.wishline.designsystem.theme.WlTheme
import com.rmakiyama.wishline.domain.Bingo
import com.rmakiyama.wishline.domain.BingoCard
import com.rmakiyama.wishline.domain.BingoLine
import com.rmakiyama.wishline.domain.BingoSlot
import com.rmakiyama.wishline.domain.SlotStatus
import com.rmakiyama.wishline.domain.WishStatus
import kotlinx.coroutines.launch

/**
 * The pool has no card on it that an effect could play on, so [card] comes up over the list for it.
 * [bingo] is celebrated until it is dismissed. After that the card closes if it [isClosed], and
 * otherwise makes way for the list again.
 */
@Composable
internal fun CardOverlay(
    card: BingoCard,
    bingo: Bingo?,
    isClosed: Boolean,
    onBingoDismissed: () -> Unit,
    onClosed: suspend () -> Unit,
    modifier: Modifier = Modifier,
) {
    val appearance = remember(card.id) { Animatable(0f) }
    // Comes up as it was before, for the cell of the wish just done to be seen turning.
    var hasTurned by remember(card.id) { mutableStateOf(bingo == null) }

    val graphicsContext = LocalGraphicsContext.current
    val celebration = remember(bingo) {
        bingo?.let { BingoCelebration(it.lines.map(BingoLine::positions), it.card.isFullyMarked, graphicsContext) }
    }
    LaunchedEffect(celebration) {
        if (celebration == null) return@LaunchedEffect
        appearance.animateTo(1f)
        hasTurned = true
        celebration.play()
    }
    val currentOnBingoDismissed by rememberUpdatedState(onBingoDismissed)
    // Turning the device recreates the screen. What was already seen does not start over.
    DisposableEffect(celebration) {
        onDispose {
            if (celebration != null) {
                celebration.release()
                currentOnBingoDismissed()
            }
        }
    }

    val closing = remember(card.id, bingo) { if (bingo == null && isClosed) CardClosing(card.markedPositions) else null }
    val currentOnClosed by rememberUpdatedState(onClosed)
    LaunchedEffect(closing) {
        if (closing == null) return@LaunchedEffect
        appearance.animateTo(1f)
        closing.play()
        currentOnClosed()
    }

    val scope = rememberCoroutineScope()
    Box(
        modifier = modifier
            .fillMaxSize()
            .graphicsLayer { alpha = appearance.value }
            .background(WlTheme.colorScheme.surface),
        contentAlignment = Alignment.Center,
    ) {
        CardFace(
            card = if (hasTurned || bingo == null) card else bingo.before,
            cellModifier = celebration?.let { it::cellModifier } ?: closing?.let { it::cellModifier } ?: { Modifier },
            lineLook = celebration?.let { it::lineLook } ?: { BingoLineLook() },
            modifier = Modifier
                .inert()
                .padding(WlTheme.spacing.l)
                .widthIn(max = 400.dp)
                .then(closing?.cardModifier ?: Modifier),
        )
        if (celebration != null) {
            BingoOverlay(
                celebration = celebration,
                onDismiss = { isForced ->
                    scope.launch {
                        if (!celebration.leave(isForced)) return@launch
                        if (!isClosed) appearance.animateTo(0f)
                        currentOnBingoDismissed()
                    }
                },
            )
        }
    }
}

@Composable
private fun CardFace(
    card: BingoCard,
    cellModifier: (position: Int) -> Modifier,
    lineLook: (positions: List<Int>) -> BingoLineLook,
    modifier: Modifier = Modifier,
) {
    val cells = remember(card) { card.slots.sortedBy { it.position }.map(BingoSlot::toCell) }
    val lines = remember(card) { card.completedLines().map { it.positions } }
    CardFrame(modifier = modifier) {
        Text(
            text = cardLabelText(card.label, card.number),
            style = WlTheme.typography.titleMedium,
            color = WlTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        BingoGrid(
            cells = cells,
            completedLines = lines,
            modifier = Modifier
                .align(Alignment.CenterHorizontally)
                .aspectRatio(1f),
            cellModifier = cellModifier,
            lineLook = lineLook,
        )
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
