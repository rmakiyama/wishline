package com.rmakiyama.wishline.domain

import kotlinx.coroutines.flow.Flow
import kotlin.time.Instant

interface WishRepository {
    fun getWishesStream(): Flow<List<Wish>>

    /** Planned wishes that sit on no open card, oldest first. */
    fun getUnassignedWishesStream(): Flow<List<Wish>>

    suspend fun add(wishes: List<Wish>)
    suspend fun changeTitle(id: WishId, title: String, at: Instant)

    /** A wish marked on a closed card stays done: that card is a record of how it ended. */
    suspend fun changeStatus(id: WishId, status: WishStatus)

    /** Only a planned wish that sits on no open card can be deleted. The closed cards it was on still list it. */
    suspend fun delete(id: WishId, at: Instant)
}
