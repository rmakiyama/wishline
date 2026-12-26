package com.rmakiyama.wishline.feature.pool

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.rmakiyama.wishline.domain.PooledWish
import com.rmakiyama.wishline.domain.WishStatus
import com.rmakiyama.wishline.usecase.GetPooledWishesStreamUseCase
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesIntoMap
import dev.zacsweers.metro.Inject
import dev.zacsweers.metrox.viewmodel.ViewModelKey
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

@ContributesIntoMap(AppScope::class)
@ViewModelKey
@Inject
class PoolViewModel(
    private val getPooledWishesStream: GetPooledWishesStreamUseCase,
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
}

data class PoolUiState(
    val wishes: List<PooledWish> = emptyList(),
    val filter: PoolFilter = PoolFilter.All,
    val isLoaded: Boolean = false,
) {
    /** Newest wish first, except that the done ones run by when they were done. */
    val visibleWishes: List<PooledWish> = when (filter) {
        PoolFilter.All -> wishes
        PoolFilter.NextCard -> wishes.filter { it.place is PoolPlace.NextCard }
        PoolFilter.OnCard -> wishes.filter { it.place is PoolPlace.Card }
        PoolFilter.Done -> wishes.filter { it.place is PoolPlace.Done }.sortedByDescending { it.wish.status.at }
        PoolFilter.Someday -> wishes.filter { it.place is PoolPlace.Someday }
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
