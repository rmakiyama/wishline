package com.rmakiyama.wishline.domain

/** Any wish at all, whatever its status. [openCardNumber] is null for one that sits on no open card. */
data class PooledWish(
    val wish: Wish,
    val openCardNumber: Int?,
    val hasBeenOnCard: Boolean,
    val isMarkedOnClosedCard: Boolean,
)
