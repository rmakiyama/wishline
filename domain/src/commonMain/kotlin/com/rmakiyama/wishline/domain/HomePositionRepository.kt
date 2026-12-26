package com.rmakiyama.wishline.domain

interface HomePositionRepository {
    /** Null until a position has been saved. The card it names may have closed since. */
    suspend fun getLast(): HomePosition?
    suspend fun save(position: HomePosition)
}
