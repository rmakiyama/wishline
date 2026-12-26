package com.rmakiyama.wishline.usecase

import com.rmakiyama.wishline.domain.HomePosition
import com.rmakiyama.wishline.domain.HomePositionRepository
import dev.zacsweers.metro.Inject

interface GetLastHomePositionUseCase {
    suspend operator fun invoke(): HomePosition?
}

@Inject
class GetLastHomePosition(
    private val homePositionRepository: HomePositionRepository,
) : GetLastHomePositionUseCase {
    override suspend operator fun invoke(): HomePosition? = homePositionRepository.getLast()
}
