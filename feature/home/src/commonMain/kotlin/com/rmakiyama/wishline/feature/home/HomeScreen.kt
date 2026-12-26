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
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.rmakiyama.wishline.core.ui.component.EditLabelDialog
import com.rmakiyama.wishline.core.ui.component.WishSheet
import com.rmakiyama.wishline.core.ui.component.WishSheetPlace
import com.rmakiyama.wishline.core.ui.component.WishSheetStatus
import com.rmakiyama.wishline.designsystem.component.WlAppBar
import com.rmakiyama.wishline.designsystem.theme.WlTheme
import com.rmakiyama.wishline.domain.BingoCardId
import com.rmakiyama.wishline.domain.HomePosition
import com.rmakiyama.wishline.domain.Wish
import com.rmakiyama.wishline.domain.WishStatus
import dev.zacsweers.metrox.viewmodel.metroViewModel
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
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

    LaunchedEffect(uiState.closedCardId) {
        uiState.closedCardId?.let {
            onCardClosed(it)
            viewModel.onClosedCardShown()
        }
    }

    HomeScreen(
        uiState = uiState,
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
        modifier = modifier,
    )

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
                is WishPlace.NextCard -> WishSheetPlace.NextCard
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
        val shuffle = remember(uiState.createdCardId) { if (createdPage >= 0) CardShuffle() else null }
        val focusManager = LocalFocusManager.current
        val lifecycle = LocalLifecycleOwner.current.lifecycle

        // The new card takes the next card's place without a scroll, so that the card seen turning
        // over is the one just filled. An effect that launches would let the old page draw once.
        DisposableEffect(shuffle) {
            if (shuffle != null) pagerState.requestScrollToPage(createdPage)
            onDispose {}
        }
        LaunchedEffect(shuffle) {
            if (shuffle == null) return@LaunchedEffect
            focusManager.clearFocus()
            // Not resumed until the selection screen has finished leaving.
            lifecycle.currentStateFlow.first { it.isAtLeast(Lifecycle.State.RESUMED) }
            // The turn starts only once both sides of the card are on screen, or the frames spent on
            // getting them there would be missing from it.
            snapshotFlow { pagerState.settledPosition() }.first { it == uiState.createdCardId?.let(HomePosition::Card) }
            shuffle.play()
            onCreatedCardShown()
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .then(if (shuffle != null) Modifier.ignoreTouches() else Modifier)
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
                userScrollEnabled = shuffle == null,
                key = { page -> uiState.cards.getOrNull(page)?.id?.value ?: NEXT_CARD_KEY },
            ) { page ->
                val card = uiState.cards.getOrNull(page)
                if (card != null) {
                    val cardShuffle = shuffle?.takeIf { card.id == uiState.createdCardId }
                    Box {
                        BingoCardPage(
                            card = card,
                            isFlipped = card.id in uiState.flippedCardIds,
                            onFlip = { onFlipCard(card.id) },
                            onSlotClick = { slot -> onWishClick(slot.wish, WishPlace.Card(card.id, card.number)) },
                            onCloseClick = { onCloseCardClick(card.id) },
                            onEditLabelClick = { onEditLabelClick(card.id) },
                            modifier = cardShuffle?.frontModifier ?: Modifier,
                            cellModifier = cardShuffle?.let { it::cellModifier } ?: { Modifier },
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
                        onWishClick = { onWishClick(it.wish, WishPlace.NextCard(hasBeenOnCard = it.hasBeenOnCard)) },
                    )
                }
            }
            PageIndicator(count = pageCount, current = pagerState.currentPage)
        }
    }
}

private const val NEXT_CARD_KEY = "next-card"

private fun Modifier.ignoreTouches(): Modifier = pointerInput(Unit) {
    awaitPointerEventScope {
        while (true) {
            awaitPointerEvent(PointerEventPass.Initial).changes.forEach { it.consume() }
        }
    }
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
private fun PageIndicator(count: Int, current: Int) {
    Row(
        modifier = Modifier.fillMaxWidth(),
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
