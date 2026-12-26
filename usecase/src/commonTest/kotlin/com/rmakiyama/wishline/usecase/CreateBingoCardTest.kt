package com.rmakiyama.wishline.usecase

import com.rmakiyama.wishline.domain.BingoCard
import com.rmakiyama.wishline.domain.BingoCardLayout
import com.rmakiyama.wishline.domain.BingoCardRepository
import com.rmakiyama.wishline.domain.HomePosition
import com.rmakiyama.wishline.domain.HomePositionRepository
import dev.mokkery.MockMode
import dev.mokkery.answering.returns
import dev.mokkery.answering.throws
import dev.mokkery.everySuspend
import dev.mokkery.matcher.any
import dev.mokkery.matcher.capture.Capture
import dev.mokkery.matcher.capture.capture
import dev.mokkery.matcher.capture.get
import dev.mokkery.mock
import dev.mokkery.verify.VerifyMode.Companion.exactly
import dev.mokkery.verify.VerifyMode.Companion.not
import dev.mokkery.verifySuspend
import io.kotest.matchers.collections.shouldContainExactlyInAnyOrder
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertFailsWith

class CreateBingoCardTest {

    private val layout = Capture.slot<BingoCardLayout>()
    private val bingoCardRepository = mock<BingoCardRepository> {
        everySuspend { create(any(), capture(layout), any()) } returns Unit
    }
    private val homePositionRepository = mock<HomePositionRepository>(MockMode.autoUnit)
    private val createBingoCard = CreateBingoCard(bingoCardRepository, homePositionRepository)

    @Test
    fun `given twenty five planned wishes, when a card is created, then the layout holds all of them`() = runTest {
        val wishes = plannedWishes(BingoCard.SLOT_COUNT)

        createBingoCard(wishes)

        layout.get().wishes shouldContainExactlyInAnyOrder wishes
    }

    @Test
    fun `given twenty five planned wishes, when a card is created, then the stored id is returned`() = runTest {
        val returned = createBingoCard(plannedWishes(BingoCard.SLOT_COUNT))

        verifySuspend(exactly(1)) { bingoCardRepository.create(returned, any(), any()) }
    }

    @Test
    fun `when a card is created, then Home is left on it`() = runTest {
        val created = createBingoCard(plannedWishes(BingoCard.SLOT_COUNT))

        verifySuspend(exactly(1)) { homePositionRepository.save(HomePosition.Card(created)) }
    }

    @Test
    fun `given the card cannot be stored, when it is created, then the position stays`() = runTest {
        everySuspend { bingoCardRepository.create(any(), any(), any()) } throws IllegalStateException("disk full")

        assertFailsWith<IllegalStateException> { createBingoCard(plannedWishes(BingoCard.SLOT_COUNT)) }

        verifySuspend(not) { homePositionRepository.save(any()) }
    }

    @Test
    fun `given the position cannot be saved, when a card is created, then its id is still returned`() = runTest {
        everySuspend { homePositionRepository.save(any()) } throws IllegalStateException("disk full")

        val returned = createBingoCard(plannedWishes(BingoCard.SLOT_COUNT))

        verifySuspend(exactly(1)) { bingoCardRepository.create(returned, any(), any()) }
    }
}
