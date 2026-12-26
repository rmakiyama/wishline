package com.rmakiyama.wishline.domain

/** Where Home was left: on an open card, or on the next card, which is still being filled. */
sealed interface HomePosition {
    data class Card(val id: BingoCardId) : HomePosition
    data object NextCard : HomePosition
}
