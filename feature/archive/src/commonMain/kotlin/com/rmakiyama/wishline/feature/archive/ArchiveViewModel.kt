package com.rmakiyama.wishline.feature.archive

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.rmakiyama.wishline.domain.BingoCard
import com.rmakiyama.wishline.usecase.GetClosedBingoCardsStreamUseCase
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesIntoMap
import dev.zacsweers.metro.Inject
import dev.zacsweers.metrox.viewmodel.ViewModelKey
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

@ContributesIntoMap(AppScope::class)
@ViewModelKey
@Inject
class ArchiveViewModel(
    getClosedBingoCardsStream: GetClosedBingoCardsStreamUseCase,
) : ViewModel() {
    val uiState: StateFlow<ArchiveUiState> = getClosedBingoCardsStream()
        .map { ArchiveUiState(cards = it, isLoaded = true) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, ArchiveUiState())
}

data class ArchiveUiState(
    /** Most recently closed first. */
    val cards: List<BingoCard> = emptyList(),
    /** Keeps the empty message from flashing before the first answer. */
    val isLoaded: Boolean = false,
)
