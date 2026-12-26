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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.rmakiyama.wishline.core.ui.component.BingoCell
import com.rmakiyama.wishline.core.ui.component.BingoCellState
import com.rmakiyama.wishline.core.ui.component.BingoGrid
import com.rmakiyama.wishline.core.ui.component.CardClosing
import com.rmakiyama.wishline.core.ui.component.CardFrame
import com.rmakiyama.wishline.core.ui.component.cardLabelText
import com.rmakiyama.wishline.designsystem.theme.WlTheme
import com.rmakiyama.wishline.domain.BingoCard

/**
 * The pool has no card on it that could be seen closing, so [card] comes up over the list for it.
 * Every slot of it is marked, as nothing done here closes a card short of that.
 */
@Composable
internal fun ClosedCardOverlay(card: BingoCard, onFinished: suspend () -> Unit, modifier: Modifier = Modifier) {
    val closing = remember(card.id) { CardClosing(card.markedPositions) }
    val appearance = remember(card.id) { Animatable(0f) }
    val currentOnFinished by rememberUpdatedState(onFinished)
    LaunchedEffect(closing) {
        appearance.animateTo(1f)
        closing.play()
        currentOnFinished()
    }

    val slots = remember(card) { card.slots.sortedBy { it.position } }
    val cells = remember(slots) { slots.map { BingoCell(it.wish.title, BingoCellState.Marked(it.wish.status.at)) } }
    val lines = remember(card) { card.completedLines().map { it.positions } }
    Box(
        modifier = modifier
            .fillMaxSize()
            .graphicsLayer { alpha = appearance.value }
            .background(WlTheme.colorScheme.surface),
        contentAlignment = Alignment.Center,
    ) {
        CardFrame(modifier = Modifier.padding(WlTheme.spacing.l).widthIn(max = 400.dp).then(closing.cardModifier)) {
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
                cellModifier = closing::cellModifier,
            )
        }
    }
}
