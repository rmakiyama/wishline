package com.rmakiyama.wishline.feature.pool

import com.rmakiyama.wishline.domain.PooledWish
import com.rmakiyama.wishline.domain.Wish
import com.rmakiyama.wishline.domain.WishId
import com.rmakiyama.wishline.domain.WishStatus
import com.rmakiyama.wishline.usecase.GetPooledWishesStreamUseCase
import dev.mokkery.answering.returns
import dev.mokkery.every
import dev.mokkery.mock
import io.kotest.matchers.booleans.shouldBeFalse
import io.kotest.matchers.booleans.shouldBeTrue
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.shouldBe
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.time.Instant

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

    private fun viewModel() = PoolViewModel(getPooledWishes)

    private fun visibleIds(filter: PoolFilter): List<String> {
        val vm = viewModel()
        vm.onFilterSelect(filter)
        return vm.uiState.value.visibleWishes.map { it.wish.id.value }
    }

    private fun pooled(id: String, status: WishStatus, openCardNumber: Int? = null) = PooledWish(
        wish = Wish(id = WishId(id), title = id, status = status, createdAt = at(1)),
        openCardNumber = openCardNumber,
    )

    private fun at(day: Int): Instant = Instant.fromEpochMilliseconds(day * 86_400_000L)
}
