package com.rmakiyama.wishline.usecase

import com.rmakiyama.wishline.domain.HomePosition
import com.rmakiyama.wishline.domain.HomePositionRepository
import dev.zacsweers.metro.Inject

interface SaveHomePositionUseCase {
    suspend operator fun invoke(position: HomePosition)
}

@Inject
class SaveHomePosition(
    private val homePositionRepository: HomePositionRepository,
) : SaveHomePositionUseCase {
    override suspend operator fun invoke(position: HomePosition) = homePositionRepository.save(position)
}
