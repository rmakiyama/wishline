package com.rmakiyama.wishline.feature.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.rmakiyama.wishline.core.ui.component.CARD_LABEL_MAX_LENGTH
import com.rmakiyama.wishline.core.ui.component.WishAction
import com.rmakiyama.wishline.domain.BingoCard
import com.rmakiyama.wishline.domain.BingoCardId
import com.rmakiyama.wishline.domain.HomePosition
import com.rmakiyama.wishline.domain.UnassignedWish
import com.rmakiyama.wishline.domain.Wish
import com.rmakiyama.wishline.domain.WishStatus
import com.rmakiyama.wishline.usecase.AddWishUseCase
import com.rmakiyama.wishline.usecase.ChangeBingoCardLabelUseCase
import com.rmakiyama.wishline.usecase.ChangeWishTitleUseCase
import com.rmakiyama.wishline.usecase.CloseBingoCardUseCase
import com.rmakiyama.wishline.usecase.CreateBingoCardUseCase
import com.rmakiyama.wishline.usecase.DeleteWishUseCase
import com.rmakiyama.wishline.usecase.GetLastHomePositionUseCase
import com.rmakiyama.wishline.usecase.GetOpenBingoCardsStreamUseCase
import com.rmakiyama.wishline.usecase.GetUnassignedWishesStreamUseCase
import com.rmakiyama.wishline.usecase.MarkWishDoneUseCase
import com.rmakiyama.wishline.usecase.MarkWishSomedayUseCase
import com.rmakiyama.wishline.usecase.RestoreWishUseCase
import com.rmakiyama.wishline.usecase.SaveHomePositionUseCase
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesIntoMap
import dev.zacsweers.metro.Inject
import dev.zacsweers.metrox.viewmodel.ViewModelKey
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

@ContributesIntoMap(AppScope::class)
@ViewModelKey
@Inject
class HomeViewModel(
    private val getOpenBingoCardsStream: GetOpenBingoCardsStreamUseCase,
    private val getUnassignedWishesStream: GetUnassignedWishesStreamUseCase,
    private val addWishUseCase: AddWishUseCase,
    private val createBingoCardUseCase: CreateBingoCardUseCase,
    private val changeWishTitleUseCase: ChangeWishTitleUseCase,
    private val markWishDoneUseCase: MarkWishDoneUseCase,
    private val markWishSomedayUseCase: MarkWishSomedayUseCase,
    private val restoreWishUseCase: RestoreWishUseCase,
    private val deleteWishUseCase: DeleteWishUseCase,
    private val closeBingoCardUseCase: CloseBingoCardUseCase,
    private val changeBingoCardLabelUseCase: ChangeBingoCardLabelUseCase,
    private val getLastHomePositionUseCase: GetLastHomePositionUseCase,
    private val saveHomePositionUseCase: SaveHomePositionUseCase,
) : ViewModel() {
    private val _uiState = MutableStateFlow(HomeUiState())
    val uiState: StateFlow<HomeUiState> = _uiState.asStateFlow()

    private var observingWishes: Job = observeUnassignedWishes()

    init {
        observeOpenCards()
        keepPosition()
    }

    private fun observeOpenCards() {
        viewModelScope.launch {
            // Null until the first answer, so the cards already there on arrival do not count as new.
            var knownIds: Set<BingoCardId>? = null
            getOpenBingoCardsStream().collect { cards ->
                val created = knownIds?.let { known -> cards.firstOrNull { it.id !in known } }
                knownIds = cards.mapTo(mutableSetOf()) { it.id }
                _uiState.update { state ->
                    state.copy(
                        cards = cards,
                        createdCardId = created?.id ?: state.createdCardId,
                        position = state.positionAmong(cards),
                        // A card can close while its dialog is up, and then there is nothing left to act on.
                        cardDialog = state.cardDialog?.takeIf { dialog -> cards.any { it.id == dialog.cardId } },
                        cardsLoaded = true,
                    )
                }
            }
        }
    }

    private fun observeUnassignedWishes(): Job = viewModelScope.launch {
        getUnassignedWishesStream().collect { wishes ->
            _uiState.update { it.copy(nextCard = it.nextCard.copy(wishes = wishes), wishesLoaded = true) }
        }
    }

    private fun keepPosition() {
        viewModelScope.launch {
            val last = getLastHomePositionUseCase()
            _uiState.update { it.copy(position = last, positionLoaded = true) }
            // Saved one at a time, so an earlier position can never land on top of a later one.
            // Creating a card stores that card as the position, so nothing is saved until it has been
            // shown, and then even a position that never changed here is saved again.
            _uiState.map { it.position to it.createdCardId }.distinctUntilChanged().drop(1)
                .collect { (position, createdCardId) ->
                    if (position != null && createdCardId == null) {
                        runCatching { saveHomePositionUseCase(position) }
                    }
                }
        }
    }

    fun onInputChange(value: String) {
        _uiState.update { it.copy(nextCard = it.nextCard.copy(input = value)) }
    }

    /** Saves the current input as a new wish. Blank input is ignored. */
    fun onAddWish() {
        val title = _uiState.value.nextCard.input.trim()
        if (title.isEmpty()) return
        _uiState.update { it.copy(nextCard = it.nextCard.copy(input = "")) }
        viewModelScope.launch {
            addWishUseCase(title)
        }
    }

    /** Only when exactly 25 wishes are waiting: any other count needs the selection screen first. */
    fun onCreateCard() {
        val nextCard = _uiState.value.nextCard
        if (nextCard.readiness != NextCardReadiness.Ready || nextCard.isCreating) return
        // The new card takes its wishes off the list, which would empty the next card before the new
        // one is there to be shown instead.
        observingWishes.cancel()
        _uiState.update {
            val filledCard = it.nextCard.copy(isCreating = true)
            it.copy(nextCard = filledCard, filledCard = filledCard)
        }
        viewModelScope.launch {
            try {
                val id = createBingoCardUseCase(nextCard.wishes.map { it.wish })
                _uiState.first { state -> state.cards.any { it.id == id } }
            } catch (e: Exception) {
                // The next card stays as it was, so the user can simply try again.
            } finally {
                observingWishes = observeUnassignedWishes()
                _uiState.update { it.copy(nextCard = it.nextCard.copy(isCreating = false)) }
            }
        }
    }

    fun onCreatedCardShown() {
        _uiState.update { it.copy(createdCardId = null, filledCard = null) }
    }

    fun onPositionChange(position: HomePosition) {
        _uiState.update { it.copy(position = position) }
    }

    fun onFlipCard(id: BingoCardId) {
        _uiState.update {
            val flipped = if (id in it.flippedCardIds) it.flippedCardIds - id else it.flippedCardIds + id
            it.copy(flippedCardIds = flipped)
        }
    }

    fun onWishClick(wish: Wish, place: WishPlace) {
        _uiState.update { it.copy(sheet = WishSheetState(wish = wish, place = place)) }
    }

    fun onDismissSheet() {
        _uiState.update { it.copy(sheet = null) }
    }

    fun onStartEditTitle() {
        _uiState.update { state ->
            state.copy(sheet = state.sheet?.let { it.copy(isEditingTitle = true, titleInput = it.wish.title) })
        }
    }

    fun onTitleInputChange(value: String) {
        _uiState.update { state -> state.copy(sheet = state.sheet?.copy(titleInput = value)) }
    }

    fun onCancelEditTitle() {
        _uiState.update { state -> state.copy(sheet = state.sheet?.copy(isEditingTitle = false)) }
    }

    fun onSaveTitle() {
        val sheet = _uiState.value.sheet ?: return
        val title = sheet.titleInput.trim()
        if (title.isEmpty()) return
        _uiState.update { it.copy(sheet = null) }
        write { changeWishTitleUseCase(sheet.wish.id, title) }
    }

    /** Ignores an action the sheet does not offer, so a stale tap cannot move a wish the wrong way. */
    fun onWishAction(action: WishAction) {
        val sheet = _uiState.value.sheet ?: return
        if (action !in sheet.actions) return
        _uiState.update { it.copy(sheet = null) }
        val id = sheet.wish.id
        write {
            when (action) {
                WishAction.Achieve -> markWishDoneUseCase(id)?.let(::onCardClosed)
                WishAction.UndoAchieve -> restoreWishUseCase(id)
                WishAction.Someday -> markWishSomedayUseCase(id)
                WishAction.Restore -> restoreWishUseCase(id)
                WishAction.Delete -> deleteWishUseCase(id)
            }
        }
    }

    fun onCloseCardClick(id: BingoCardId) {
        _uiState.update { it.copy(cardDialog = CardDialog.CloseConfirm(id)) }
    }

    fun onConfirmClose() {
        val dialog = _uiState.value.cardDialog as? CardDialog.CloseConfirm ?: return
        _uiState.update { it.copy(cardDialog = null) }
        write {
            closeBingoCardUseCase(dialog.cardId)
            onCardClosed(dialog.cardId)
        }
    }

    private fun onCardClosed(id: BingoCardId) {
        _uiState.update { it.copy(closedCardId = id) }
    }

    fun onClosedCardShown() {
        _uiState.update { it.copy(closedCardId = null) }
    }

    fun onEditLabelClick(id: BingoCardId) {
        _uiState.update { state ->
            val label = state.cards.firstOrNull { it.id == id }?.label.orEmpty()
            state.copy(cardDialog = CardDialog.EditLabel(id, input = label))
        }
    }

    fun onLabelInputChange(value: String) {
        _uiState.update { state ->
            val dialog = state.cardDialog as? CardDialog.EditLabel ?: return@update state
            state.copy(cardDialog = dialog.copy(input = value.take(CARD_LABEL_MAX_LENGTH)))
        }
    }

    fun onSaveLabel() {
        val dialog = _uiState.value.cardDialog as? CardDialog.EditLabel ?: return
        _uiState.update { it.copy(cardDialog = null) }
        write { changeBingoCardLabelUseCase(dialog.cardId, dialog.input) }
    }

    fun onDismissCardDialog() {
        _uiState.update { it.copy(cardDialog = null) }
    }

    /**
     * Not rethrown: an uncaught failure here would kill the app, while the wish is still as it was
     * and the streams keep showing it.
     */
    private fun write(block: suspend () -> Unit) {
        viewModelScope.launch {
            runCatching { block() }
        }
    }
}

data class HomeUiState(
    val cards: List<BingoCard> = emptyList(),
    val nextCard: NextCardUiState = NextCardUiState(),
    /**
     * Set when a card appears in the stream, so the screen can shuffle it in. A card only appears by
     * being created, whether here or on the selection screen.
     */
    val createdCardId: BingoCardId? = null,
    /** The next card as it was when a card was last made from it, for that card to turn over from. */
    val filledCard: NextCardUiState? = null,
    /** Where the carousel last rested. Null when it never has, so there is nowhere to return to. */
    val position: HomePosition? = null,
    /**
     * Set when a card is closed from this screen, so that it can be shown in the archive. A card
     * closed from another screen does not count: HOME would open it on some later visit.
     */
    val closedCardId: BingoCardId? = null,
    val flippedCardIds: Set<BingoCardId> = emptySet(),
    val sheet: WishSheetState? = null,
    val cardDialog: CardDialog? = null,
    private val cardsLoaded: Boolean = false,
    private val wishesLoaded: Boolean = false,
    private val positionLoaded: Boolean = false,
) {
    /**
     * Nothing is drawn until everything has answered, so the next card never flashes empty and the
     * carousel never opens on one card only to jump to another.
     */
    val isLoaded: Boolean get() = cardsLoaded && wishesLoaded && positionLoaded

    /** The page [position] is on, or the first page once its card is no longer open. */
    val positionPage: Int
        get() = when (position) {
            is HomePosition.Card -> cards.indexOfFirst { it.id == position.id }.coerceAtLeast(0)
            HomePosition.NextCard -> cards.size
            null -> 0
        }

    /**
     * [position] once the open cards become [newCards]. When its card closes, the page that takes its
     * place is the one after it, which is also where the carousel comes to rest if it is on screen.
     */
    fun positionAmong(newCards: List<BingoCard>): HomePosition? {
        if (position !is HomePosition.Card || newCards.any { it.id == position.id }) return position
        val index = cards.indexOfFirst { it.id == position.id }
        if (index < 0) return position
        return newCards.getOrNull(index)?.let { HomePosition.Card(it.id) } ?: HomePosition.NextCard
    }

    val dialogCard: BingoCard? get() = cardDialog?.let { dialog -> cards.firstOrNull { it.id == dialog.cardId } }
}

data class NextCardUiState(
    val wishes: List<UnassignedWish> = emptyList(),
    val input: String = "",
    val isCreating: Boolean = false,
) {
    val readiness: NextCardReadiness
        get() = when {
            wishes.size < BingoCard.SLOT_COUNT -> NextCardReadiness.Filling
            wishes.size == BingoCard.SLOT_COUNT -> NextCardReadiness.Ready
            else -> NextCardReadiness.Overflowing
        }
}

enum class NextCardReadiness { Filling, Ready, Overflowing }

sealed interface CardDialog {
    val cardId: BingoCardId

    data class CloseConfirm(override val cardId: BingoCardId) : CardDialog
    data class EditLabel(override val cardId: BingoCardId, val input: String) : CardDialog
}

sealed interface WishPlace {
    data class NextCard(val hasBeenOnCard: Boolean) : WishPlace
    data class Card(val id: BingoCardId, val number: Int) : WishPlace
}

/**
 * The wish is a snapshot from when the sheet opened. Every action closes the sheet, so it never
 * has to follow a wish that changes underneath it.
 */
data class WishSheetState(
    val wish: Wish,
    val place: WishPlace,
    val isEditingTitle: Boolean = false,
    val titleInput: String = "",
) {
    /** A wish on the next card is always planned, so its place alone decides. */
    val actions: List<WishAction>
        get() = when (place) {
            is WishPlace.NextCard -> buildList {
                add(WishAction.Achieve)
                add(WishAction.Someday)
                if (!place.hasBeenOnCard) add(WishAction.Delete)
            }
            is WishPlace.Card -> when (wish.status) {
                is WishStatus.Planned -> listOf(WishAction.Achieve, WishAction.Someday)
                is WishStatus.Done -> listOf(WishAction.UndoAchieve)
                is WishStatus.Someday -> listOf(WishAction.Restore)
            }
        }
}
