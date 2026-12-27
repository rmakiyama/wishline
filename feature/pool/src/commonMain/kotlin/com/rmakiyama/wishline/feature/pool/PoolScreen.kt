package com.rmakiyama.wishline.feature.pool

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.rmakiyama.wishline.core.ui.component.WishSheet
import com.rmakiyama.wishline.core.ui.component.WishSheetPlace
import com.rmakiyama.wishline.core.ui.component.WishSheetStatus
import com.rmakiyama.wishline.core.ui.component.inert
import com.rmakiyama.wishline.core.ui.icon.WlIcons
import com.rmakiyama.wishline.core.ui.text.toMonthDayText
import com.rmakiyama.wishline.designsystem.component.WlAppBar
import com.rmakiyama.wishline.designsystem.theme.WlTheme
import com.rmakiyama.wishline.domain.BingoCardId
import com.rmakiyama.wishline.domain.PooledWish
import com.rmakiyama.wishline.domain.WishId
import com.rmakiyama.wishline.domain.WishStatus
import dev.zacsweers.metrox.viewmodel.metroViewModel
import kotlinx.coroutines.flow.first
import org.jetbrains.compose.resources.stringResource

/** The button and the gap on both sides of it, so the last row can scroll clear of it. */
private val FabClearance = 88.dp

@Composable
fun PoolScreen(
    onCardClosed: (BingoCardId) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: PoolViewModel = metroViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    val lifecycle = LocalLifecycleOwner.current.lifecycle
    Box(modifier) {
        PoolScreen(
            uiState = uiState,
            onFilterSelect = viewModel::onFilterSelect,
            onWishClick = viewModel::onWishClick,
            onAddClick = viewModel::onAddClick,
            modifier = if (uiState.cardInFront != null) Modifier.inert() else Modifier,
        )
        uiState.cardInFront?.let { card ->
            CardOverlay(
                card = card,
                bingo = uiState.bingo,
                isClosed = uiState.closedCard != null,
                onBingoDismissed = viewModel::onBingoDismissed,
                onClosed = {
                    onCardClosed(card.id)
                    // Covers the list until the archive does, or until the user has gone back before that.
                    try {
                        lifecycle.currentStateFlow.first { !it.isAtLeast(Lifecycle.State.RESUMED) }
                        lifecycle.currentStateFlow.first { it.isAtLeast(Lifecycle.State.RESUMED) }
                    } finally {
                        viewModel.onClosedCardShown()
                    }
                },
            )
        }
    }

    uiState.wishSheet?.let { sheet ->
        WishSheet(
            title = sheet.pooled.wish.title,
            place = sheet.pooled.openCardNumber?.let(WishSheetPlace::Card)
                ?: WishSheetPlace.NextCard.takeIf { sheet.pooled.place is PoolPlace.NextCard },
            status = when (sheet.pooled.wish.status) {
                is WishStatus.Planned -> WishSheetStatus.Planned
                is WishStatus.Done -> WishSheetStatus.Done
                is WishStatus.Someday -> WishSheetStatus.Someday
            },
            actions = sheet.actions,
            isEditingTitle = sheet.isEditingTitle,
            titleInput = sheet.titleInput,
            onDismiss = viewModel::onDismissWishSheet,
            onStartEditTitle = viewModel::onStartEditTitle,
            onTitleInputChange = viewModel::onTitleInputChange,
            onSaveTitle = viewModel::onSaveTitle,
            onCancelEditTitle = viewModel::onCancelEditTitle,
            onAction = viewModel::onWishAction,
        )
    }
    uiState.addSheet?.let { sheet ->
        AddSheet(
            input = sheet.input,
            onInputChange = viewModel::onAddInputChange,
            onSubmit = viewModel::onAddWish,
            onDismiss = viewModel::onDismissAddSheet,
        )
    }
}

@Composable
private fun PoolScreen(
    uiState: PoolUiState,
    onFilterSelect: (PoolFilter) -> Unit,
    onWishClick: (PooledWish) -> Unit,
    onAddClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Scaffold(
        topBar = {
            WlAppBar(title = stringResource(Res.string.pool_title))
        },
        floatingActionButton = {
            FloatingActionButton(onClick = onAddClick) {
                Icon(WlIcons.Plus, contentDescription = stringResource(Res.string.pool_add_wish))
            }
        },
        modifier = modifier,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
    ) { paddingValues ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues),
        ) {
            FilterChips(selected = uiState.filter, onSelect = onFilterSelect)
            when {
                !uiState.isLoaded -> Unit
                uiState.visibleWishes.isEmpty() -> EmptyMessage()
                else -> WishList(uiState = uiState, onWishClick = onWishClick)
            }
        }
    }
}

@Composable
private fun FilterChips(selected: PoolFilter, onSelect: (PoolFilter) -> Unit) {
    val scrollState = rememberScrollState()
    // The check mark widens a selected chip, and the last one then grows past the edge of the screen.
    // The first one can be selected without a tap, while the row is scrolled away from it.
    LaunchedEffect(selected, scrollState.maxValue) {
        when (selected) {
            PoolFilter.entries.first() -> scrollState.animateScrollTo(0)
            PoolFilter.entries.last() -> scrollState.animateScrollTo(scrollState.maxValue)
            else -> Unit
        }
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(scrollState)
            .padding(horizontal = WlTheme.spacing.m),
        horizontalArrangement = Arrangement.spacedBy(WlTheme.spacing.s),
    ) {
        PoolFilter.entries.forEach { filter ->
            val isSelected = filter == selected
            FilterChip(
                selected = isSelected,
                onClick = { onSelect(filter) },
                label = { Text(filter.label()) },
                leadingIcon = if (isSelected) {
                    {
                        Icon(
                            WlIcons.Check,
                            contentDescription = null,
                            modifier = Modifier.size(FilterChipDefaults.IconSize),
                        )
                    }
                } else {
                    null
                },
            )
        }
    }
}

@Composable
private fun EmptyMessage() {
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Text(
            text = stringResource(Res.string.pool_empty),
            style = WlTheme.typography.bodyLarge,
            color = WlTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun WishList(uiState: PoolUiState, onWishClick: (PooledWish) -> Unit) {
    // Item keys would hold the scroll on a wish both filters share, so each filter starts at its own top.
    val listState = key(uiState.filter) { rememberLazyListState() }
    key(uiState.filter) { ShowNewFirst(uiState.visibleWishes.first().wish.id, listState) }
    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = FabClearance),
    ) {
        items(uiState.visibleWishes, key = { it.wish.id.value }) { pooled ->
            WishRow(pooled = pooled, onClick = { onWishClick(pooled) })
            HorizontalDivider(color = WlTheme.colorScheme.surfaceContainerHigh)
        }
    }
}

/** Item keys hold the scroll where it was, which would leave a wish just added out of sight above it. */
@Composable
private fun ShowNewFirst(firstId: WishId, listState: LazyListState) {
    var shownFirst by rememberSaveable { mutableStateOf(firstId.value) }
    LaunchedEffect(firstId) {
        if (shownFirst != firstId.value) {
            shownFirst = firstId.value
            listState.scrollToItem(0)
        }
    }
}

@Composable
private fun WishRow(pooled: PooledWish, onClick: () -> Unit) {
    val someday = pooled.place is PoolPlace.Someday
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .heightIn(min = 48.dp)
            .padding(horizontal = WlTheme.spacing.m, vertical = WlTheme.spacing.s),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(WlTheme.spacing.s + WlTheme.spacing.xs),
    ) {
        Text(
            text = pooled.wish.title,
            style = WlTheme.typography.bodyLarge,
            color = if (someday) WlTheme.colorScheme.outline else WlTheme.colorScheme.onSurface,
            textDecoration = if (someday) TextDecoration.LineThrough else null,
            modifier = Modifier.weight(1f),
        )
        PlaceBadge(pooled)
    }
}

@Composable
private fun PlaceBadge(pooled: PooledWish) {
    val colors = WlTheme.colorScheme
    val extended = WlTheme.extendedColors
    val (text, contentColor, frame) = when (val place = pooled.place) {
        PoolPlace.NextCard -> Triple(
            stringResource(Res.string.pool_badge_next_card),
            colors.onSurfaceVariant,
            Modifier.border(1.dp, colors.outlineVariant, CircleShape),
        )
        is PoolPlace.Card -> Triple(
            stringResource(Res.string.pool_badge_card, place.number),
            colors.onPrimaryContainer,
            Modifier.background(colors.primaryContainer, CircleShape),
        )
        PoolPlace.Done -> Triple(
            stringResource(Res.string.pool_badge_done, pooled.wish.status.at.toMonthDayText()),
            extended.onFill,
            Modifier.background(extended.fill, CircleShape),
        )
        PoolPlace.Someday -> Triple(
            stringResource(Res.string.pool_badge_someday),
            colors.onSurfaceVariant,
            Modifier.background(colors.surfaceContainerHighest, CircleShape),
        )
    }
    Text(
        text = text,
        style = WlTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
        color = contentColor,
        maxLines = 1,
        modifier = frame.padding(horizontal = 10.dp, vertical = WlTheme.spacing.xs),
    )
}

@Composable
private fun PoolFilter.label(): String = stringResource(
    when (this) {
        PoolFilter.All -> Res.string.pool_filter_all
        PoolFilter.NextCard -> Res.string.pool_filter_next_card
        PoolFilter.OnCard -> Res.string.pool_filter_on_card
        PoolFilter.Done -> Res.string.pool_filter_done
        PoolFilter.Someday -> Res.string.pool_filter_someday
    },
)
