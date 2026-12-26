package com.rmakiyama.wishline.usecase

import com.rmakiyama.wishline.domain.PooledWish
import com.rmakiyama.wishline.domain.WishQueries
import dev.zacsweers.metro.Inject
import kotlinx.coroutines.flow.Flow

interface GetPooledWishesStreamUseCase {
    operator fun invoke(): Flow<List<PooledWish>>
}

@Inject
class GetPooledWishesStream(
    private val wishQueries: WishQueries,
) : GetPooledWishesStreamUseCase {
    override operator fun invoke(): Flow<List<PooledWish>> = wishQueries.getPooledWishesStream()
}
