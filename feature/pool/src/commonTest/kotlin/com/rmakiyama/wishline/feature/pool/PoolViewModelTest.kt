package com.rmakiyama.wishline.feature.pool

import com.rmakiyama.wishline.core.ui.component.WishAction
import com.rmakiyama.wishline.domain.BingoCard
import com.rmakiyama.wishline.domain.BingoCardId
import com.rmakiyama.wishline.domain.PooledWish
import com.rmakiyama.wishline.domain.Wish
import com.rmakiyama.wishline.domain.WishId
import com.rmakiyama.wishline.domain.WishStatus
import com.rmakiyama.wishline.usecase.AddWishUseCase
import com.rmakiyama.wishline.usecase.ChangeWishTitleUseCase
import com.rmakiyama.wishline.usecase.DeleteWishUseCase
import com.rmakiyama.wishline.usecase.GetClosedBingoCardsStreamUseCase
import com.rmakiyama.wishline.usecase.GetPooledWishesStreamUseCase
import com.rmakiyama.wishline.usecase.MarkWishDoneUseCase
import com.rmakiyama.wishline.usecase.MarkWishSomedayUseCase
import com.rmakiyama.wishline.usecase.RestoreWishUseCase
import dev.mokkery.MockMode
import dev.mokkery.answering.returns
import dev.mokkery.answering.throws
import dev.mokkery.every
import dev.mokkery.everySuspend
import dev.mokkery.matcher.any
import dev.mokkery.mock
import dev.mokkery.verify.VerifyMode.Companion.not
import dev.mokkery.verifySuspend
import io.kotest.matchers.booleans.shouldBeFalse
import io.kotest.matchers.booleans.shouldBeTrue
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.shouldBe
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.time.Instant
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain

@OptIn(ExperimentalCoroutinesApi::class)
class PoolViewModelTest {

    private val dispatcher = UnconfinedTestDispatcher()
    private val pooled = MutableStateFlow(
        listOf(
            pooled("next", WishStatus.Planned(at(1))),
            pooled("on-card", WishStatus.Planned(at(1)), openCardNumber = 3),
            pooled("done-early", WishStatus.Done(at(2))),
            pooled("done-late-on-card", WishStatus.Done(at(5)), openCardNumber = 3),
            pooled("someday", WishStatus.Someday(at(4))),
            pooled("someday-on-card", WishStatus.Someday(at(4)), openCardNumber = 3),
        ),
    )
    private val getPooledWishes = mock<GetPooledWishesStreamUseCase> {
        every { invoke() } returns pooled
    }
    private val getClosedCards = mock<GetClosedBingoCardsStreamUseCase> {
        every { invoke() } returns flowOf(listOf(closedCard("c0"), closedCard("c1")))
    }
    private val addWish = mock<AddWishUseCase> {
        everySuspend { invoke(any<String>()) } returns Unit
    }
    private val changeTitle = mock<ChangeWishTitleUseCase>(MockMode.autoUnit)
    private val markDone = mock<MarkWishDoneUseCase> {
        everySuspend { invoke(any()) } returns null
    }
    private val markSomeday = mock<MarkWishSomedayUseCase>(MockMode.autoUnit)
    private val restore = mock<RestoreWishUseCase>(MockMode.autoUnit)
    private val delete = mock<DeleteWishUseCase>(MockMode.autoUnit)

    @BeforeTest
    fun setUp() {
        Dispatchers.setMain(dispatcher)
    }

    @AfterTest
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `given nothing has been emitted, then the screen is not loaded`() = runTest(dispatcher) {
        every { getPooledWishes.invoke() } returns emptyFlow()

        viewModel().uiState.value.isLoaded.shouldBeFalse()
    }

    @Test
    fun `given an empty pool has been emitted, then the screen is loaded`() = runTest(dispatcher) {
        pooled.value = emptyList()

        viewModel().uiState.value.isLoaded.shouldBeTrue()
    }

    @Test
    fun `given no filter was chosen, then every wish is shown in stream order`() = runTest(dispatcher) {
        viewModel().uiState.value.visibleWishes shouldBe pooled.value
    }

    @Test
    fun `when filtering by the next card, then only planned wishes on no open card are shown`() = runTest(dispatcher) {
        visibleIds(PoolFilter.NextCard) shouldContainExactly listOf("next")
    }

    @Test
    fun `when filtering by on a card, then only planned wishes on an open card are shown`() = runTest(dispatcher) {
        visibleIds(PoolFilter.OnCard) shouldContainExactly listOf("on-card")
    }

    @Test
    fun `when filtering by done, then the latest done comes first`() = runTest(dispatcher) {
        visibleIds(PoolFilter.Done) shouldContainExactly listOf("done-late-on-card", "done-early")
    }

    @Test
    fun `when filtering by someday, then only someday wishes are shown`() = runTest(dispatcher) {
        visibleIds(PoolFilter.Someday) shouldContainExactly listOf("someday", "someday-on-card")
    }

    @Test
    fun `given a filter is chosen, when a wish changes, then the filter stays`() = runTest(dispatcher) {
        val vm = viewModel()
        vm.onFilterSelect(PoolFilter.Done)

        pooled.value = listOf(
            pooled("next", WishStatus.Done(at(6))),
            pooled("on-card", WishStatus.Planned(at(1)), openCardNumber = 3),
        )

        vm.uiState.value.visibleWishes.map { it.wish.id.value } shouldContainExactly listOf("next")
    }

    @Test
    fun `given a wish that has never been on a card, when it is opened, then it offers achieve, someday and delete`() = runTest(dispatcher) {
        actionsFor(pooled("w1", WishStatus.Planned(at(1)))) shouldContainExactly
            listOf(WishAction.Achieve, WishAction.Someday, WishAction.Delete)
    }

    @Test
    fun `given a wish back from a closed card, when it is opened, then delete is not offered`() = runTest(dispatcher) {
        actionsFor(pooled("w1", WishStatus.Planned(at(1)), hasBeenOnCard = true)) shouldContainExactly
            listOf(WishAction.Achieve, WishAction.Someday)
    }

    @Test
    fun `given a planned wish on an open card, when it is opened, then it offers achieve and someday`() = runTest(dispatcher) {
        actionsFor(pooled("w1", WishStatus.Planned(at(1)), openCardNumber = 3, hasBeenOnCard = true)) shouldContainExactly
            listOf(WishAction.Achieve, WishAction.Someday)
    }

    @Test
    fun `given a done wish, when it is opened, then it only offers undo`() = runTest(dispatcher) {
        actionsFor(pooled("w1", WishStatus.Done(at(2)))) shouldContainExactly listOf(WishAction.UndoAchieve)
    }

    @Test
    fun `given a wish done on a closed card, when it is opened, then it offers nothing`() = runTest(dispatcher) {
        actionsFor(
            pooled("w1", WishStatus.Done(at(2)), hasBeenOnCard = true, isMarkedOnClosedCard = true),
        ).shouldBeEmpty()
    }

    @Test
    fun `given a someday wish, when it is opened, then it only offers restore`() = runTest(dispatcher) {
        actionsFor(pooled("w1", WishStatus.Someday(at(2)))) shouldContainExactly listOf(WishAction.Restore)
    }

    @Test
    fun `given an open sheet, when an action is chosen, then the sheet closes`() = runTest(dispatcher) {
        val vm = viewModelWithSheet(pooled("w1", WishStatus.Planned(at(1))))

        vm.onWishAction(WishAction.Achieve)

        vm.uiState.value.wishSheet.shouldBeNull()
    }

    @Test
    fun `given a planned wish, when achieve is chosen, then it is marked done`() = runTest(dispatcher) {
        viewModelWithSheet(pooled("w1", WishStatus.Planned(at(1)))).onWishAction(WishAction.Achieve)

        verifySuspend { markDone.invoke(WishId("w1")) }
    }

    @Test
    fun `given a planned wish, when someday is chosen, then it is marked someday`() = runTest(dispatcher) {
        viewModelWithSheet(pooled("w1", WishStatus.Planned(at(1)))).onWishAction(WishAction.Someday)

        verifySuspend { markSomeday.invoke(WishId("w1")) }
    }

    @Test
    fun `given a done wish, when undo is chosen, then it returns to planned`() = runTest(dispatcher) {
        viewModelWithSheet(pooled("w1", WishStatus.Done(at(2)))).onWishAction(WishAction.UndoAchieve)

        verifySuspend { restore.invoke(WishId("w1")) }
    }

    @Test
    fun `given a someday wish, when restore is chosen, then it returns to planned`() = runTest(dispatcher) {
        viewModelWithSheet(pooled("w1", WishStatus.Someday(at(2)))).onWishAction(WishAction.Restore)

        verifySuspend { restore.invoke(WishId("w1")) }
    }

    @Test
    fun `given a wish that has never been on a card, when delete is chosen, then it is deleted`() = runTest(dispatcher) {
        viewModelWithSheet(pooled("w1", WishStatus.Planned(at(1)))).onWishAction(WishAction.Delete)

        verifySuspend { delete.invoke(WishId("w1")) }
    }

    @Test
    fun `given a wish done on a closed card, when undo is chosen, then nothing happens`() = runTest(dispatcher) {
        viewModelWithSheet(
            pooled("w1", WishStatus.Done(at(2)), hasBeenOnCard = true, isMarkedOnClosedCard = true),
        ).onWishAction(WishAction.UndoAchieve)

        verifySuspend(not) { restore.invoke(any()) }
    }

    @Test
    fun `given the change fails, when an action is chosen, then the screen keeps working`() = runTest(dispatcher) {
        everySuspend { markDone.invoke(any()) } throws IllegalStateException()
        val vm = viewModelWithSheet(pooled("w1", WishStatus.Planned(at(1))))

        vm.onWishAction(WishAction.Achieve)
        vm.onFilterSelect(PoolFilter.Done)

        vm.uiState.value.filter shouldBe PoolFilter.Done
    }

    @Test
    fun `given the last slot of a card, when it is achieved, then the screen is told to show the closed card`() = runTest(dispatcher) {
        everySuspend { markDone.invoke(any()) } returns BingoCardId("c1")
        val vm = viewModelWithSheet(pooled("w1", WishStatus.Planned(at(1)), openCardNumber = 3))

        vm.onWishAction(WishAction.Achieve)

        vm.uiState.value.closedCard shouldBe closedCard("c1")
    }

    @Test
    fun `given a closed card has been shown, then it is not asked to show it again`() = runTest(dispatcher) {
        everySuspend { markDone.invoke(any()) } returns BingoCardId("c1")
        val vm = viewModelWithSheet(pooled("w1", WishStatus.Planned(at(1)), openCardNumber = 3))
        vm.onWishAction(WishAction.Achieve)

        vm.onClosedCardShown()

        vm.uiState.value.closedCard.shouldBeNull()
    }

    @Test
    fun `given editing has started, then the input holds the current title`() = runTest(dispatcher) {
        val vm = viewModelWithSheet(pooled("w1", WishStatus.Planned(at(1))))

        vm.onStartEditTitle()

        vm.uiState.value.wishSheet?.titleInput shouldBe "w1"
    }

    @Test
    fun `given a new title with spaces around it, when it is saved, then it is stored trimmed`() = runTest(dispatcher) {
        val vm = viewModelWithSheet(pooled("w1", WishStatus.Planned(at(1))))
        vm.onStartEditTitle()

        vm.onTitleInputChange(" 朝焼けを見る ")
        vm.onSaveTitle()

        verifySuspend { changeTitle.invoke(WishId("w1"), "朝焼けを見る") }
    }

    @Test
    fun `given a blank title, when it is saved, then nothing is stored`() = runTest(dispatcher) {
        val vm = viewModelWithSheet(pooled("w1", WishStatus.Planned(at(1))))
        vm.onStartEditTitle()

        vm.onTitleInputChange("  ")
        vm.onSaveTitle()

        verifySuspend(not) { changeTitle.invoke(any(), any()) }
    }

    @Test
    fun `given input with spaces around it, when it is added, then it is saved trimmed`() = runTest(dispatcher) {
        viewModelWithAddInput(" 朝焼けを見る ").onAddWish()

        verifySuspend { addWish.invoke("朝焼けを見る") }
    }

    @Test
    fun `when a wish is added, then the add sheet stays up with an empty field`() = runTest(dispatcher) {
        val vm = viewModelWithAddInput("朝焼けを見る")

        vm.onAddWish()

        vm.uiState.value.addSheet shouldBe AddSheetState(input = "")
    }

    @Test
    fun `given the done filter, when a wish is added, then the whole pool is shown`() = runTest(dispatcher) {
        val vm = viewModelWithAddInput("朝焼けを見る")
        vm.onFilterSelect(PoolFilter.Done)

        vm.onAddWish()

        vm.uiState.value.filter shouldBe PoolFilter.All
    }

    @Test
    fun `given the next card filter, when a wish is added, then the filter stays`() = runTest(dispatcher) {
        val vm = viewModelWithAddInput("朝焼けを見る")
        vm.onFilterSelect(PoolFilter.NextCard)

        vm.onAddWish()

        vm.uiState.value.filter shouldBe PoolFilter.NextCard
    }

    @Test
    fun `given saving fails, when a wish is added, then what was typed comes back`() = runTest(dispatcher) {
        everySuspend { addWish.invoke(any<String>()) } throws IllegalStateException("disk full")
        val vm = viewModelWithAddInput("朝焼けを見る")

        vm.onAddWish()

        vm.uiState.value.addSheet?.input shouldBe "朝焼けを見る"
    }

    @Test
    fun `given blank input, when it is added, then nothing is saved`() = runTest(dispatcher) {
        viewModelWithAddInput("  ").onAddWish()

        verifySuspend(not) { addWish.invoke(any<String>()) }
    }

    private fun viewModel() = PoolViewModel(
        getPooledWishesStream = getPooledWishes,
        getClosedBingoCardsStream = getClosedCards,
        addWishUseCase = addWish,
        changeWishTitleUseCase = changeTitle,
        markWishDoneUseCase = markDone,
        markWishSomedayUseCase = markSomeday,
        restoreWishUseCase = restore,
        deleteWishUseCase = delete,
    )

    private fun viewModelWithSheet(pooled: PooledWish) = viewModel().apply { onWishClick(pooled) }

    private fun viewModelWithAddInput(input: String) = viewModel().apply {
        onAddClick()
        onAddInputChange(input)
    }

    private fun actionsFor(pooled: PooledWish): List<WishAction> =
        viewModelWithSheet(pooled).uiState.value.wishSheet?.actions.orEmpty()

    private fun visibleIds(filter: PoolFilter): List<String> {
        val vm = viewModel()
        vm.onFilterSelect(filter)
        return vm.uiState.value.visibleWishes.map { it.wish.id.value }
    }

    private fun closedCard(id: String) = BingoCard(
        id = BingoCardId(id),
        number = 1,
        label = null,
        createdAt = at(1),
        closedAt = at(2),
        slots = emptyList(),
    )

    private fun pooled(
        id: String,
        status: WishStatus,
        openCardNumber: Int? = null,
        hasBeenOnCard: Boolean = false,
        isMarkedOnClosedCard: Boolean = false,
    ) = PooledWish(
        wish = Wish(id = WishId(id), title = id, status = status, createdAt = at(1)),
        openCardNumber = openCardNumber,
        hasBeenOnCard = hasBeenOnCard,
        isMarkedOnClosedCard = isMarkedOnClosedCard,
    )

    private fun at(day: Int): Instant = Instant.fromEpochMilliseconds(day * 86_400_000L)
}
