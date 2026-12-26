package com.rmakiyama.wishline.usecase

import com.rmakiyama.wishline.domain.BingoCardId
import com.rmakiyama.wishline.domain.BingoCardRepository
import com.rmakiyama.wishline.domain.WishId
import com.rmakiyama.wishline.domain.WishQueries
import com.rmakiyama.wishline.domain.WishRepository
import com.rmakiyama.wishline.domain.WishStatus
import dev.zacsweers.metro.Inject
import kotlin.time.Clock

/**
 * Marking the last slot of a card closes it: nothing on it is left to decide. The two are separate
 * writes, so a card can end up marked all over and still open; closing it by hand then does the rest.
 */
interface MarkWishDoneUseCase {
    /** Returns the card this closed, or null when it stays open or the wish is on none. */
    suspend operator fun invoke(id: WishId): BingoCardId?
}

@Inject
class MarkWishDone(
    private val wishRepository: WishRepository,
    private val wishQueries: WishQueries,
    private val bingoCardRepository: BingoCardRepository,
) : MarkWishDoneUseCase {
    override suspend operator fun invoke(id: WishId): BingoCardId? {
        val at = Clock.System.now()
        wishRepository.changeStatus(id, WishStatus.Done(at))
        return wishQueries.fullyMarkedOpenCardId(id)?.also { bingoCardRepository.close(it, at) }
    }
}
