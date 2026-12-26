package com.rmakiyama.wishline.feature.home

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalGraphicsContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.rmakiyama.wishline.core.ui.component.BingoCelebration
import com.rmakiyama.wishline.core.ui.component.BingoLineLook
import com.rmakiyama.wishline.core.ui.component.BingoOverlay
import com.rmakiyama.wishline.core.ui.component.CardClosing
import com.rmakiyama.wishline.core.ui.component.EditLabelDialog
import com.rmakiyama.wishline.core.ui.component.WishSheet
import com.rmakiyama.wishline.core.ui.component.WishSheetPlace
import com.rmakiyama.wishline.core.ui.component.WishSheetStatus
import com.rmakiyama.wishline.core.ui.component.inert
import com.rmakiyama.wishline.designsystem.component.WlAppBar
import com.rmakiyama.wishline.designsystem.theme.WlTheme
import com.rmakiyama.wishline.domain.BingoCardId
import com.rmakiyama.wishline.domain.BingoLine
import com.rmakiyama.wishline.domain.HomePosition
import com.rmakiyama.wishline.domain.Wish
import com.rmakiyama.wishline.domain.WishStatus
import dev.zacsweers.metrox.viewmodel.metroViewModel
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource

@Composable
fun HomeScreen(
    onSelectClick: () -> Unit,
    onCardClosed: (BingoCardId) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: HomeViewModel = metroViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val closing = remember(uiState.cardToArchive) {
        uiState.cardToArchive?.let { id -> CardClosing(uiState.card(id)?.markedPositions.orEmpty()) }
    }
    LaunchedEffect(closing) {
        val id = uiState.cardToArchive
        if (id == null || closing == null) return@LaunchedEffect
        lifecycle.awaitResumed()
        closing.play()
        onCardClosed(id)
        // The card stays on its page until the archive covers it. Waiting to be resumed again is for
        // going back before that, which leaves HOME on screen all along.
        try {
            lifecycle.currentStateFlow.first { !it.isAtLeast(Lifecycle.State.RESUMED) }
            lifecycle.awaitResumed()
        } finally {
            viewModel.onClosedCardShown()
        }
    }

    val bingo = uiState.bingo
    val graphicsContext = LocalGraphicsContext.current
    val celebration = remember(bingo) { bingo?.let { BingoCelebration(it.lines.map(BingoLine::positions), it.card.isFullyMarked, graphicsContext) } }
    val scope = rememberCoroutineScope()
    LaunchedEffect(celebration) {
        if (celebration == null) return@LaunchedEffect
        lifecycle.awaitResumed()
        celebration.play()
    }
    // Not played again on coming back: the card may have changed from another screen by then.
    DisposableEffect(celebration) {
        onDispose {
            if (celebration != null) {
                celebration.release()
                viewModel.onBingoDismissed()
            }
        }
    }

    Box(modifier) {
        HomeScreen(
            uiState = uiState,
            celebration = celebration,
            closing = closing,
            onInputChange = viewModel::onInputChange,
            onAddWish = viewModel::onAddWish,
            onCreateCard = viewModel::onCreateCard,
            onSelectClick = onSelectClick,
            onCreatedCardShown = viewModel::onCreatedCardShown,
            onPositionChange = viewModel::onPositionChange,
            onFlipCard = viewModel::onFlipCard,
            onWishClick = viewModel::onWishClick,
            onCloseCardClick = viewModel::onCloseCardClick,
            onEditLabelClick = viewModel::onEditLabelClick,
        )
        if (celebration != null) {
            BingoOverlay(
                celebration = celebration,
                onDismiss = { isForced ->
                    scope.launch { if (celebration.leave(isForced)) viewModel.onBingoDismissed() }
                },
            )
        }
    }

    val dialog = uiState.cardDialog
    val dialogCard = uiState.dialogCard
    if (dialog != null && dialogCard != null) {
        when (dialog) {
            is CardDialog.CloseConfirm -> CloseCardSheet(
                returningCount = dialogCard.wishesReturningOnClose().size,
                onConfirm = viewModel::onConfirmClose,
                onDismiss = viewModel::onDismissCardDialog,
            )
            is CardDialog.EditLabel -> EditLabelDialog(
                input = dialog.input,
                cardNumber = dialogCard.number,
                onInputChange = viewModel::onLabelInputChange,
                onSave = viewModel::onSaveLabel,
                onDismiss = viewModel::onDismissCardDialog,
            )
        }
    }

    val sheet = uiState.sheet
    if (sheet != null) {
        WishSheet(
            title = sheet.wish.title,
            place = when (val place = sheet.place) {
                WishPlace.NextCard -> WishSheetPlace.NextCard
                is WishPlace.Card -> WishSheetPlace.Card(place.number)
            },
            status = when (sheet.wish.status) {
                is WishStatus.Planned -> WishSheetStatus.Planned
                is WishStatus.Done -> WishSheetStatus.Done
                is WishStatus.Someday -> WishSheetStatus.Someday
            },
            actions = sheet.actions,
            isEditingTitle = sheet.isEditingTitle,
            titleInput = sheet.titleInput,
            onDismiss = viewModel::onDismissSheet,
            onStartEditTitle = viewModel::onStartEditTitle,
            onTitleInputChange = viewModel::onTitleInputChange,
            onSaveTitle = viewModel::onSaveTitle,
            onCancelEditTitle = viewModel::onCancelEditTitle,
            onAction = viewModel::onWishAction,
        )
    }
}

@Composable
private fun HomeScreen(
    uiState: HomeUiState,
    celebration: BingoCelebration?,
    closing: CardClosing?,
    onInputChange: (String) -> Unit,
    onAddWish: () -> Unit,
    onCreateCard: () -> Unit,
    onSelectClick: () -> Unit,
    onCreatedCardShown: () -> Unit,
    onPositionChange: (HomePosition) -> Unit,
    onFlipCard: (BingoCardId) -> Unit,
    onWishClick: (Wish, WishPlace) -> Unit,
    onCloseCardClick: (BingoCardId) -> Unit,
    onEditLabelClick: (BingoCardId) -> Unit,
    modifier: Modifier = Modifier,
) {
    Scaffold(
        topBar = {
            WlAppBar(
                title = {
                    Image(
                        painter = painterResource(Res.drawable.logo_wishline),
                        contentDescription = stringResource(Res.string.home_title),
                    )
                },
            )
        },
        modifier = modifier,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
    ) { paddingValues ->
        if (!uiState.isLoaded) {
            Box(Modifier.fillMaxSize().padding(paddingValues))
            return@Scaffold
        }
        // The next card is always the last page.
        val pageCount by rememberUpdatedState(uiState.cards.size + 1)
        // Not saved as an index: cards can come and go while HOME is off screen, and the index
        // would then point at a different page.
        val pagerState = remember { PagerState(currentPage = uiState.positionPage) { pageCount } }

        LaunchedEffect(pagerState) {
            snapshotFlow { pagerState.settledPosition() }.filterNotNull().collect(onPositionChange)
        }

        val createdPage = uiState.cards.indexOfFirst { it.id == uiState.createdCardId }
        val graphicsContext = LocalGraphicsContext.current
        val shuffle = remember(uiState.createdCardId) { if (createdPage >= 0) CardShuffle(graphicsContext) else null }
        val isShowingEffect = shuffle != null || celebration != null || uiState.isClosing
        val focusManager = LocalFocusManager.current
        val keyboard = WindowInsets.ime
        val density = LocalDensity.current

        val lifecycle = LocalLifecycleOwner.current.lifecycle

        // The new card takes the next card's place without a scroll, so that the card seen turning
        // over is the one just filled. An effect that launches would let the old page draw once.
        DisposableEffect(shuffle) {
            if (shuffle != null) pagerState.requestScrollToPage(createdPage)
            onDispose { shuffle?.release() }
        }
        LaunchedEffect(shuffle) {
            if (shuffle == null) return@LaunchedEffect
            focusManager.clearFocus()
            // Not resumed until the selection screen has finished leaving.
            lifecycle.awaitResumed()
            // The turn starts only once both sides of the card are on screen, or the frames spent on
            // getting them there would be missing from it.
            snapshotFlow { pagerState.settledPosition() }.first { it == uiState.createdCardId?.let(HomePosition::Card) }
            // The card keeps growing until the keyboard is gone, and would no longer fit its pictures.
            withTimeoutOrNull(KEYBOARD_TIMEOUT_MILLIS) { snapshotFlow { keyboard.getBottom(density) }.first { it == 0 } }
            shuffle.play()
            onCreatedCardShown()
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .then(if (isShowingEffect) Modifier.inert() else Modifier)
                .padding(paddingValues)
                .imePadding()
                .padding(top = WlTheme.spacing.s, bottom = WlTheme.spacing.m),
            verticalArrangement = Arrangement.spacedBy(WlTheme.spacing.m),
        ) {
            HorizontalPager(
                state = pagerState,
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentPadding = PaddingValues(horizontal = WlTheme.spacing.l),
                pageSpacing = WlTheme.spacing.s + WlTheme.spacing.xs,
                userScrollEnabled = !isShowingEffect,
                key = { page -> uiState.cards.getOrNull(page)?.id?.value ?: NEXT_CARD_KEY },
            ) { page ->
                val card = uiState.cards.getOrNull(page)
                if (card != null) {
                    val cardShuffle = shuffle?.takeIf { card.id == uiState.createdCardId }
                    val cardCelebration = celebration?.takeIf { card.id == uiState.bingo?.card?.id }
                    val cardClosing = closing?.takeIf { card.id == uiState.cardToArchive }
                    Box {
                        BingoCardPage(
                            card = card,
                            isFlipped = card.id in uiState.flippedCardIds,
                            onFlip = { onFlipCard(card.id) },
                            onSlotClick = { slot -> onWishClick(slot.wish, WishPlace.Card(card.id, card.number)) },
                            onCloseClick = { onCloseCardClick(card.id) },
                            onEditLabelClick = { onEditLabelClick(card.id) },
                            modifier = cardShuffle?.frontModifier ?: cardClosing?.cardModifier ?: Modifier,
                            cellModifier = cardShuffle?.let { it::cellModifier }
                                ?: cardCelebration?.let { it::cellModifier }
                                ?: cardClosing?.let { it::cellModifier }
                                ?: { Modifier },
                            lineLook = cardCelebration?.let { it::lineLook } ?: { BingoLineLook() },
                        )
                        if (cardShuffle != null) {
                            ShuffledCardBack(
                                card = card,
                                filledCard = uiState.filledCard,
                                modifier = cardShuffle.backModifier,
                            )
                        }
                    }
                } else {
                    NextCardPage(
                        uiState = uiState.nextCard,
                        onInputChange = onInputChange,
                        onAddWish = onAddWish,
                        onCreateCard = onCreateCard,
                        onSelectClick = onSelectClick,
                        onWishClick = { onWishClick(it, WishPlace.NextCard) },
                    )
                }
            }
            // Gone before the archive opens: HOME gets taller then, and it would be seen jumping down.
            PageIndicator(
                count = pageCount,
                current = pagerState.currentPage,
                modifier = closing?.surroundingsModifier ?: Modifier,
            )
        }
    }
}

/** Twice as long as a keyboard takes to leave. A card that never turned over would lock the screen. */
private const val KEYBOARD_TIMEOUT_MILLIS = 600L

private const val NEXT_CARD_KEY = "next-card"

private suspend fun Lifecycle.awaitResumed() {
    currentStateFlow.first { it.isAtLeast(Lifecycle.State.RESUMED) }
}

/**
 * Read from the page's key rather than its index, because the pager moves its index to follow a
 * card only when it is measured, a step behind the cards themselves.
 */
private fun PagerState.settledPosition(): HomePosition? {
    val key = layoutInfo.visiblePagesInfo.firstOrNull { it.index == settledPage }?.key as? String ?: return null
    return if (key == NEXT_CARD_KEY) HomePosition.NextCard else HomePosition.Card(BingoCardId(key))
}

@Composable
private fun PageIndicator(count: Int, current: Int, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp, alignment = Alignment.CenterHorizontally),
    ) {
        repeat(count) { index ->
            val active = index == current
            Box(
                modifier = Modifier
                    .animateContentSize()
                    .height(6.dp)
                    .width(if (active) 18.dp else 6.dp)
                    .clip(CircleShape)
                    .background(
                        if (active) WlTheme.colorScheme.primary else WlTheme.colorScheme.outlineVariant,
                    ),
            )
        }
    }
}
