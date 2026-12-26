package com.rmakiyama.wishline.feature.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.rmakiyama.wishline.core.ui.component.CARD_LABEL_MAX_LENGTH
import com.rmakiyama.wishline.core.ui.component.WishAction
import com.rmakiyama.wishline.domain.BingoCard
import com.rmakiyama.wishline.domain.BingoCardId
import com.rmakiyama.wishline.domain.BingoLine
import com.rmakiyama.wishline.domain.HomePosition
import com.rmakiyama.wishline.domain.UnassignedWish
import com.rmakiyama.wishline.domain.Wish
import com.rmakiyama.wishline.domain.WishId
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
import kotlin.time.Clock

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
                        openCards = cards,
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
        when (action) {
            WishAction.Achieve -> achieve(id, sheet.place)
            WishAction.UndoAchieve -> write { restoreWishUseCase(id) }
            WishAction.Someday -> write { markWishSomedayUseCase(id) }
            WishAction.Restore -> write { restoreWishUseCase(id) }
            WishAction.Delete -> write { deleteWishUseCase(id) }
        }
    }

    /** Holds the card as marked before it is stored: the last slot also closes it, taking it off the list. */
    private fun achieve(id: WishId, place: WishPlace) {
        val card = (place as? WishPlace.Card)?.let { _uiState.value.card(it.id) }
        val marked = card?.marking(id, Clock.System.now())
        val lines = marked?.completedLines().orEmpty() - card?.completedLines().orEmpty().toSet()
        if (marked != null && lines.isNotEmpty()) {
            _uiState.update {
                it.copy(
                    bingo = Bingo(marked, lines),
                    // The lines are drawn on the front only.
                    flippedCardIds = it.flippedCardIds - marked.id,
                    closingCard = marked.takeIf(BingoCard::isFullyMarked),
                )
            }
        }
        viewModelScope.launch {
            runCatching { markWishDoneUseCase(id) }
                .onSuccess { closedId ->
                    _uiState.update { if (closedId != null) it.copy(closedCardId = closedId) else it.keepingOpen(card?.id) }
                }
                .onFailure { _uiState.update { it.copy(bingo = it.bingo?.takeIf { bingo -> bingo.card.id != card?.id }).keepingOpen(card?.id) } }
        }
    }

    fun onBingoDismissed() {
        _uiState.update { it.copy(bingo = null) }
    }

    fun onCloseCardClick(id: BingoCardId) {
        _uiState.update { it.copy(cardDialog = CardDialog.CloseConfirm(id)) }
    }

    fun onConfirmClose() {
        val dialog = _uiState.value.cardDialog as? CardDialog.CloseConfirm ?: return
        _uiState.update {
            it.copy(
                cardDialog = null,
                // The cells that sink are on the front only.
                flippedCardIds = it.flippedCardIds - dialog.cardId,
                closingCard = it.card(dialog.cardId),
            )
        }
        viewModelScope.launch {
            runCatching { closeBingoCardUseCase(dialog.cardId) }
                .onSuccess { _uiState.update { it.copy(closedCardId = dialog.cardId) } }
                .onFailure { _uiState.update { it.keepingOpen(dialog.cardId) } }
        }
    }

    fun onClosedCardShown() {
        _uiState.update(HomeUiState::withoutClosedCard)
    }

    fun onEditLabelClick(id: BingoCardId) {
        _uiState.update { state ->
            val label = state.card(id)?.label.orEmpty()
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
    private val openCards: List<BingoCard> = emptyList(),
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
    /** Set while the lines a wish just completed are being celebrated. */
    val bingo: Bingo? = null,
    /** A card being closed from this screen, kept here until the archive has taken over. */
    private val closingCard: BingoCard? = null,
    private val closedCardId: BingoCardId? = null,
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

    /** Stays as it is on its page while an effect plays on it, even when storing the change closes it. */
    private val heldCard: BingoCard? = bingo?.card ?: closingCard

    val cards: List<BingoCard> =
        if (heldCard == null) openCards else (openCards.filter { it.id != heldCard.id } + heldCard).sortedBy { it.number }

    /**
     * The page [position] is on, or the first page once its card is no longer open. A held card comes
     * first: what is still to be shown of it is not to be missed for having left the screen.
     */
    val positionPage: Int
        get() = when {
            heldCard != null -> cards.indexOf(heldCard)
            position is HomePosition.Card -> cards.indexOfFirst { it.id == position.id }.coerceAtLeast(0)
            position == HomePosition.NextCard -> cards.size
            else -> 0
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

    /**
     * The card to show in the archive next, once its lines have been celebrated. A card closed from
     * another screen does not count: HOME would open it on some later visit.
     */
    val cardToArchive: BingoCardId? get() = closedCardId.takeIf { bingo == null }

    /** On its way out, so nothing on it can be acted on any more. */
    val isClosing: Boolean get() = closingCard != null

    /** The card [id] is not closing after all. */
    fun keepingOpen(id: BingoCardId?): HomeUiState = copy(closingCard = closingCard?.takeIf { it.id != id })

    /** Once the archive has taken over from the closed card. */
    fun withoutClosedCard(): HomeUiState =
        copy(position = positionAmong(openCards), closingCard = null, closedCardId = null)

    val dialogCard: BingoCard? get() = cardDialog?.let { card(it.cardId) }

    fun card(id: BingoCardId): BingoCard? = cards.firstOrNull { it.id == id }
}

/** [lines] are the ones [card] has just completed, of all it has. */
data class Bingo(val card: BingoCard, val lines: List<BingoLine>)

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
