package com.rmakiyama.wishline.domain

import kotlinx.coroutines.flow.Flow

/** Reads whose answer is not a [Wish]; writes go through [WishRepository]. */
interface WishQueries {
    /** Every wish there is, newest first. */
    fun getPooledWishesStream(): Flow<List<PooledWish>>

    fun getUnassignedWishesStream(): Flow<List<UnassignedWish>>

    /** A someday slot is never marked, so a card keeping one is never answered here. */
    suspend fun fullyMarkedOpenCardId(id: WishId): BingoCardId?
}
