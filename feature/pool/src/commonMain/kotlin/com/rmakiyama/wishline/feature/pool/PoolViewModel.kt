package com.rmakiyama.wishline.feature.pool

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.rmakiyama.wishline.core.ui.component.WishAction
import com.rmakiyama.wishline.domain.Bingo
import com.rmakiyama.wishline.domain.BingoCard
import com.rmakiyama.wishline.domain.PooledWish
import com.rmakiyama.wishline.domain.WishId
import com.rmakiyama.wishline.domain.WishStatus
import com.rmakiyama.wishline.usecase.AddWishUseCase
import com.rmakiyama.wishline.usecase.ChangeWishTitleUseCase
import com.rmakiyama.wishline.usecase.DeleteWishUseCase
import com.rmakiyama.wishline.usecase.GetOpenBingoCardsStreamUseCase
import com.rmakiyama.wishline.usecase.GetPooledWishesStreamUseCase
import com.rmakiyama.wishline.usecase.MarkWishDoneUseCase
import com.rmakiyama.wishline.usecase.MarkWishSomedayUseCase
import com.rmakiyama.wishline.usecase.RestoreWishUseCase
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesIntoMap
import dev.zacsweers.metro.Inject
import dev.zacsweers.metrox.viewmodel.ViewModelKey
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlin.time.Clock

@ContributesIntoMap(AppScope::class)
@ViewModelKey
@Inject
class PoolViewModel(
    private val getPooledWishesStream: GetPooledWishesStreamUseCase,
    private val getOpenBingoCardsStream: GetOpenBingoCardsStreamUseCase,
    private val addWishUseCase: AddWishUseCase,
    private val changeWishTitleUseCase: ChangeWishTitleUseCase,
    private val markWishDoneUseCase: MarkWishDoneUseCase,
    private val markWishSomedayUseCase: MarkWishSomedayUseCase,
    private val restoreWishUseCase: RestoreWishUseCase,
    private val deleteWishUseCase: DeleteWishUseCase,
) : ViewModel() {
    private val _uiState = MutableStateFlow(PoolUiState())
    val uiState: StateFlow<PoolUiState> = _uiState.asStateFlow()

    init {
        observePooledWishes()
    }

    private fun observePooledWishes() {
        viewModelScope.launch {
            getPooledWishesStream().collect { wishes ->
                _uiState.update { it.copy(wishes = wishes, isLoaded = true) }
            }
        }
    }

    fun onFilterSelect(filter: PoolFilter) {
        _uiState.update { it.copy(filter = filter) }
    }

    fun onAddClick() {
        _uiState.update { it.copy(addSheet = AddSheetState()) }
    }

    fun onDismissAddSheet() {
        _uiState.update { it.copy(addSheet = null) }
    }

    fun onAddInputChange(value: String) {
        _uiState.update { state -> state.copy(addSheet = state.addSheet?.copy(input = value)) }
    }

    /**
     * Leaves the sheet up with an empty field, so wishes can be written down one after another.
     * A filter that would hide the new wish gives way to the whole list.
     */
    fun onAddWish() {
        val title = _uiState.value.addSheet?.input?.trim()
        if (title.isNullOrEmpty()) return
        _uiState.update {
            it.copy(
                addSheet = AddSheetState(),
                filter = if (it.filter == PoolFilter.NextCard) it.filter else PoolFilter.All,
            )
        }
        viewModelScope.launch {
            runCatching { addWishUseCase(title) }.onFailure { returnToInput(title) }
        }
    }

    /** What was typed exists nowhere else, but it must not overwrite the next wish already being typed. */
    private fun returnToInput(title: String) {
        _uiState.update { state ->
            state.copy(addSheet = state.addSheet?.let { if (it.input.isEmpty()) it.copy(input = title) else it })
        }
    }

    fun onWishClick(pooled: PooledWish) {
        _uiState.update { it.copy(wishSheet = WishSheetState(pooled)) }
    }

    fun onDismissWishSheet() {
        _uiState.update { it.copy(wishSheet = null) }
    }

    fun onStartEditTitle() {
        _uiState.update { state ->
            state.copy(
                wishSheet = state.wishSheet?.let { it.copy(isEditingTitle = true, titleInput = it.pooled.wish.title) },
            )
        }
    }

    fun onTitleInputChange(value: String) {
        _uiState.update { state -> state.copy(wishSheet = state.wishSheet?.copy(titleInput = value)) }
    }

    fun onCancelEditTitle() {
        _uiState.update { state -> state.copy(wishSheet = state.wishSheet?.copy(isEditingTitle = false)) }
    }

    fun onSaveTitle() {
        val sheet = _uiState.value.wishSheet ?: return
        val title = sheet.titleInput.trim()
        if (title.isEmpty()) return
        _uiState.update { it.copy(wishSheet = null) }
        write { changeWishTitleUseCase(sheet.pooled.wish.id, title) }
    }

    /** Ignores an action the sheet does not offer, so a stale tap cannot move a wish the wrong way. */
    fun onWishAction(action: WishAction) {
        val sheet = _uiState.value.wishSheet ?: return
        if (action !in sheet.actions) return
        _uiState.update { it.copy(wishSheet = null) }
        val id = sheet.pooled.wish.id
        write {
            when (action) {
                WishAction.Achieve -> achieve(id)
                WishAction.UndoAchieve -> restoreWishUseCase(id)
                WishAction.Someday -> markWishSomedayUseCase(id)
                WishAction.Restore -> restoreWishUseCase(id)
                WishAction.Delete -> deleteWishUseCase(id)
            }
        }
    }

    /** Looks for the card before the wish is stored as done: the last slot closes it, taking it off the open ones. */
    private suspend fun achieve(id: WishId) {
        val card = getOpenBingoCardsStream().first().firstOrNull { card -> card.slots.any { it.wish.id == id } }
        val bingo = card?.bingoOn(id, Clock.System.now())
        val closedId = markWishDoneUseCase(id)
        if (bingo == null) return
        _uiState.update {
            // Taking over from a closed card would leave that one without its close.
            if (it.cardInFront != null) return@update it
            it.copy(bingo = bingo, closedCard = bingo.card.takeIf { card -> card.id == closedId })
        }
    }

    fun onBingoDismissed() {
        _uiState.update { it.copy(bingo = null) }
    }

    fun onClosedCardShown() {
        _uiState.update { it.copy(closedCard = null) }
    }

    /**
     * Not rethrown: an uncaught failure here would kill the app, while the wish is still as it was
     * and the stream keeps showing it.
     */
    private fun write(block: suspend () -> Unit) {
        viewModelScope.launch {
            runCatching { block() }
        }
    }
}

data class PoolUiState(
    val wishes: List<PooledWish> = emptyList(),
    val filter: PoolFilter = PoolFilter.All,
    val isLoaded: Boolean = false,
    val wishSheet: WishSheetState? = null,
    val addSheet: AddSheetState? = null,
    /** Set while the lines a wish done here just completed are being celebrated. */
    val bingo: Bingo? = null,
    /** Set when a wish done here was the last one on its card, so that the card can be shown closing. */
    val closedCard: BingoCard? = null,
) {
    /** The card an effect plays on, over the list. A closed one is celebrated before it closes. */
    val cardInFront: BingoCard? get() = bingo?.card ?: closedCard

    /** Newest wish first, except that the done ones run by when they were done. */
    val visibleWishes: List<PooledWish> = when (filter) {
        PoolFilter.All -> wishes
        PoolFilter.NextCard -> wishes.filter { it.place is PoolPlace.NextCard }
        PoolFilter.OnCard -> wishes.filter { it.place is PoolPlace.Card }
        PoolFilter.Done -> wishes.filter { it.place is PoolPlace.Done }.sortedByDescending { it.wish.status.at }
        PoolFilter.Someday -> wishes.filter { it.place is PoolPlace.Someday }
    }
}

data class AddSheetState(val input: String = "")

/**
 * The wish is a snapshot from when the sheet opened. Every action closes the sheet, so it never
 * has to follow a wish that changes underneath it.
 */
data class WishSheetState(
    val pooled: PooledWish,
    val isEditingTitle: Boolean = false,
    val titleInput: String = "",
) {
    val actions: List<WishAction>
        get() = when (pooled.place) {
            PoolPlace.NextCard -> listOf(WishAction.Achieve, WishAction.Someday, WishAction.Delete)
            is PoolPlace.Card -> listOf(WishAction.Achieve, WishAction.Someday)
            PoolPlace.Done -> if (pooled.isMarkedOnClosedCard) emptyList() else listOf(WishAction.UndoAchieve)
            PoolPlace.Someday -> listOf(WishAction.Restore)
        }
}

enum class PoolFilter { All, NextCard, OnCard, Done, Someday }

/** The one place a wish is listed under. Every wish has exactly one, so the filters never overlap. */
sealed interface PoolPlace {
    data object NextCard : PoolPlace
    data class Card(val number: Int) : PoolPlace
    data object Done : PoolPlace
    data object Someday : PoolPlace
}

/** A done or someday wish is listed as such even while it still sits on an open card. */
val PooledWish.place: PoolPlace
    get() = when (wish.status) {
        is WishStatus.Planned -> openCardNumber?.let(PoolPlace::Card) ?: PoolPlace.NextCard
        is WishStatus.Done -> PoolPlace.Done
        is WishStatus.Someday -> PoolPlace.Someday
    }
