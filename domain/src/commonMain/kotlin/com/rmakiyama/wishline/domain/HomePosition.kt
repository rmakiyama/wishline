package com.rmakiyama.wishline.domain

/** Where the home carousel rests: on an open card, or on the next card still being filled. */
sealed interface HomePosition {
    data class Card(val id: BingoCardId) : HomePosition
    data object NextCard : HomePosition
}
