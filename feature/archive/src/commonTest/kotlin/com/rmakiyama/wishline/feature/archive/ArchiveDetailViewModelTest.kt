package com.rmakiyama.wishline.feature.archive

import com.rmakiyama.wishline.domain.BingoCard
import com.rmakiyama.wishline.domain.BingoCardId
import com.rmakiyama.wishline.usecase.ChangeBingoCardLabelUseCase
import com.rmakiyama.wishline.usecase.GetClosedBingoCardsStreamUseCase
import dev.mokkery.MockMode
import dev.mokkery.answering.returns
import dev.mokkery.answering.throws
import dev.mokkery.every
import dev.mokkery.everySuspend
import dev.mokkery.matcher.any
import dev.mokkery.mock
import dev.mokkery.verify.VerifyMode.Companion.exactly
import dev.mokkery.verify.VerifyMode.Companion.not
import dev.mokkery.verifySuspend
import io.kotest.matchers.booleans.shouldBeFalse
import io.kotest.matchers.booleans.shouldBeTrue
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.shouldBe
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.time.Instant

@OptIn(ExperimentalCoroutinesApi::class)
class ArchiveDetailViewModelTest {

    private val dispatcher = UnconfinedTestDispatcher()
    private val closedCards = MutableStateFlow(listOf(card("c1", label = "春"), card("c2", label = null)))

    private val getClosedCards = mock<GetClosedBingoCardsStreamUseCase> {
        every { invoke() } returns closedCards
    }
    private val changeLabel = mock<ChangeBingoCardLabelUseCase>(MockMode.autoUnit)

    @BeforeTest
    fun setUp() {
        Dispatchers.setMain(dispatcher)
    }

    @AfterTest
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `given several closed cards, then the one asked for is shown`() = runTest(dispatcher) {
        val vm = viewModel("c2")

        vm.uiState.value.card?.id shouldBe BingoCardId("c2")
    }

    @Test
    fun `given the label changes, then the shown card follows`() = runTest(dispatcher) {
        val vm = viewModel("c1")

        closedCards.value = listOf(card("c1", label = "夏"))

        vm.uiState.value.card?.label shouldBe "夏"
    }

    @Test
    fun `when the card is flipped, then its back shows`() = runTest(dispatcher) {
        val vm = viewModel("c1")

        vm.onFlip()

        vm.uiState.value.isFlipped.shouldBeTrue()
    }

    @Test
    fun `when the card is flipped twice, then its front shows again`() = runTest(dispatcher) {
        val vm = viewModel("c1")

        vm.onFlip()
        vm.onFlip()

        vm.uiState.value.isFlipped.shouldBeFalse()
    }

    @Test
    fun `given a card with a label, when it is edited, then the current label is offered`() = runTest(dispatcher) {
        val vm = viewModel("c1")

        vm.onEditLabelClick()

        vm.uiState.value.labelInput shouldBe "春"
    }

    @Test
    fun `given a card without a label, when it is edited, then the input starts empty`() = runTest(dispatcher) {
        val vm = viewModel("c2")

        vm.onEditLabelClick()

        vm.uiState.value.labelInput shouldBe ""
    }

    @Test
    fun `given a label longer than the header holds, when it is typed, then the rest is dropped`() = runTest(dispatcher) {
        val vm = viewModel("c1")
        vm.onEditLabelClick()

        vm.onLabelInputChange("あ".repeat(40))

        vm.uiState.value.labelInput?.length shouldBe 30
    }

    @Test
    fun `given a new label, when it is saved, then the card gets that label`() = runTest(dispatcher) {
        val vm = viewModel("c1")
        vm.onEditLabelClick()
        vm.onLabelInputChange("夏")

        vm.onSaveLabel()

        verifySuspend(exactly(1)) { changeLabel.invoke(BingoCardId("c1"), "夏") }
    }

    @Test
    fun `given a new label, when it is saved, then the dialog closes`() = runTest(dispatcher) {
        val vm = viewModel("c1")
        vm.onEditLabelClick()

        vm.onSaveLabel()

        vm.uiState.value.labelInput.shouldBeNull()
    }

    @Test
    fun `given a new label, when the dialog is dismissed, then nothing is stored`() = runTest(dispatcher) {
        val vm = viewModel("c1")
        vm.onEditLabelClick()
        vm.onLabelInputChange("夏")

        vm.onDismissLabelDialog()

        verifySuspend(not) { changeLabel.invoke(any(), any()) }
    }

    @Test
    fun `given saving fails, when a label is saved, then the card stays on the screen`() = runTest(dispatcher) {
        everySuspend { changeLabel.invoke(any(), any()) } throws IllegalStateException("disk full")
        val vm = viewModel("c1")
        vm.onEditLabelClick()

        vm.onSaveLabel()

        vm.uiState.value.card?.id shouldBe BingoCardId("c1")
    }

    private fun viewModel(id: String) = ArchiveDetailViewModel(BingoCardId(id), getClosedCards, changeLabel)

    private fun card(id: String, label: String?): BingoCard = BingoCard(
        id = BingoCardId(id),
        number = 1,
        label = label,
        createdAt = Instant.fromEpochMilliseconds(0),
        closedAt = Instant.fromEpochMilliseconds(1),
        slots = emptyList(),
    )
}
