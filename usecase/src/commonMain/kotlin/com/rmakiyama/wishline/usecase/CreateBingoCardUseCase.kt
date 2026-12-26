package com.rmakiyama.wishline.usecase

import com.rmakiyama.wishline.domain.BingoCardId
import com.rmakiyama.wishline.domain.BingoCardLayout
import com.rmakiyama.wishline.domain.BingoCardRepository
import com.rmakiyama.wishline.domain.HomePosition
import com.rmakiyama.wishline.domain.HomePositionRepository
import com.rmakiyama.wishline.domain.Wish
import dev.zacsweers.metro.Inject
import kotlin.time.Clock
import kotlin.uuid.Uuid

interface CreateBingoCardUseCase {
    suspend operator fun invoke(wishes: List<Wish>): BingoCardId
}

@Inject
class CreateBingoCard(
    private val bingoCardRepository: BingoCardRepository,
    private val homePositionRepository: HomePositionRepository,
) : CreateBingoCardUseCase {
    /** The one shuffle a card ever gets: from here on its layout is fixed. */
    override suspend operator fun invoke(wishes: List<Wish>): BingoCardId {
        val id = BingoCardId(Uuid.random().toString())
        bingoCardRepository.create(id, BingoCardLayout.of(wishes.shuffled()), Clock.System.now())
        // Home shows a new card first, even if the app ends before Home is seen again. The card
        // exists by now, so failing to note the position must not read as failing to create it.
        runCatching { homePositionRepository.save(HomePosition.Card(id)) }
        return id
    }
}
