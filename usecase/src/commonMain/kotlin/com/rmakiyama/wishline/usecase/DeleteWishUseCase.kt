package com.rmakiyama.wishline.usecase

import com.rmakiyama.wishline.domain.WishId
import com.rmakiyama.wishline.domain.WishRepository
import dev.zacsweers.metro.Inject
import kotlin.time.Clock

interface DeleteWishUseCase {
    suspend operator fun invoke(id: WishId)
}

@Inject
class DeleteWish(
    private val wishRepository: WishRepository,
) : DeleteWishUseCase {
    override suspend operator fun invoke(id: WishId) {
        wishRepository.delete(id, Clock.System.now())
    }
}
