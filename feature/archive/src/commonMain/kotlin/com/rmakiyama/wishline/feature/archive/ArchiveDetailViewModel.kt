package com.rmakiyama.wishline.feature.archive

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.rmakiyama.wishline.core.ui.component.CARD_LABEL_MAX_LENGTH
import com.rmakiyama.wishline.domain.BingoCard
import com.rmakiyama.wishline.domain.BingoCardId
import com.rmakiyama.wishline.usecase.ChangeBingoCardLabelUseCase
import com.rmakiyama.wishline.usecase.GetClosedBingoCardsStreamUseCase
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.Assisted
import dev.zacsweers.metro.AssistedFactory
import dev.zacsweers.metro.AssistedInject
import dev.zacsweers.metro.ContributesIntoMap
import dev.zacsweers.metrox.viewmodel.ManualViewModelAssistedFactory
import dev.zacsweers.metrox.viewmodel.ManualViewModelAssistedFactoryKey
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

@AssistedInject
class ArchiveDetailViewModel(
    @Assisted private val cardId: BingoCardId,
    private val getClosedBingoCardsStream: GetClosedBingoCardsStreamUseCase,
    private val changeBingoCardLabelUseCase: ChangeBingoCardLabelUseCase,
) : ViewModel() {
    private val _uiState = MutableStateFlow(ArchiveDetailUiState())
    val uiState: StateFlow<ArchiveDetailUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            getClosedBingoCardsStream().collect { cards ->
                _uiState.update { state -> state.copy(card = cards.firstOrNull { it.id == cardId }) }
            }
        }
    }

    fun onFlip() {
        _uiState.update { it.copy(isFlipped = !it.isFlipped) }
    }

    fun onEditLabelClick() {
        _uiState.update { it.copy(labelInput = it.card?.label.orEmpty()) }
    }

    fun onLabelInputChange(value: String) {
        _uiState.update { it.copy(labelInput = value.take(CARD_LABEL_MAX_LENGTH)) }
    }

    fun onSaveLabel() {
        val label = _uiState.value.labelInput ?: return
        onDismissLabelDialog()
        viewModelScope.launch {
            // Not rethrown: an uncaught failure here would kill the app, while the card keeps its old label.
            runCatching { changeBingoCardLabelUseCase(cardId, label) }
        }
    }

    fun onDismissLabelDialog() {
        _uiState.update { it.copy(labelInput = null) }
    }

    @AssistedFactory
    @ManualViewModelAssistedFactoryKey
    @ContributesIntoMap(AppScope::class)
    fun interface Factory : ManualViewModelAssistedFactory {
        fun create(cardId: BingoCardId): ArchiveDetailViewModel
    }
}

data class ArchiveDetailUiState(
    /** Null until the card has been read. */
    val card: BingoCard? = null,
    val isFlipped: Boolean = false,
    /** Not null while the label is being edited. */
    val labelInput: String? = null,
)
