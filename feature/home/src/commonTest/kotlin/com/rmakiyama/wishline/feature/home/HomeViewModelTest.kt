package com.rmakiyama.wishline.feature.home

import com.rmakiyama.wishline.domain.BingoCard
import com.rmakiyama.wishline.domain.BingoCardId
import com.rmakiyama.wishline.domain.BingoLine
import com.rmakiyama.wishline.domain.BingoSlot
import com.rmakiyama.wishline.domain.HomePosition
import com.rmakiyama.wishline.domain.SlotStatus
import com.rmakiyama.wishline.domain.UnassignedWish
import com.rmakiyama.wishline.domain.Wish
import com.rmakiyama.wishline.domain.WishId
import com.rmakiyama.wishline.domain.WishStatus
import com.rmakiyama.wishline.core.ui.component.WishAction
import com.rmakiyama.wishline.usecase.AddWishUseCase
import com.rmakiyama.wishline.usecase.ChangeBingoCardLabelUseCase
import com.rmakiyama.wishline.usecase.CloseBingoCardUseCase
import com.rmakiyama.wishline.usecase.ChangeWishTitleUseCase
import com.rmakiyama.wishline.usecase.DeleteWishUseCase
import com.rmakiyama.wishline.usecase.GetLastHomePositionUseCase
import com.rmakiyama.wishline.usecase.MarkWishDoneUseCase
import com.rmakiyama.wishline.usecase.MarkWishSomedayUseCase
import com.rmakiyama.wishline.usecase.RestoreWishUseCase
import com.rmakiyama.wishline.usecase.SaveHomePositionUseCase
import com.rmakiyama.wishline.usecase.CreateBingoCardUseCase
import com.rmakiyama.wishline.usecase.GetOpenBingoCardsStreamUseCase
import com.rmakiyama.wishline.usecase.GetUnassignedWishesStreamUseCase
import dev.mokkery.answering.calls
import dev.mokkery.answering.returns
import dev.mokkery.answering.throws
import dev.mokkery.every
import dev.mokkery.everySuspend
import dev.mokkery.matcher.any
import dev.mokkery.MockMode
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
import kotlinx.coroutines.awaitCancellation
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
class HomeViewModelTest {

    private val dispatcher = UnconfinedTestDispatcher()
    private val openCards = MutableStateFlow<List<BingoCard>>(emptyList())
    private val unassigned = MutableStateFlow<List<UnassignedWish>>(emptyList())

    private val getOpenCards = mock<GetOpenBingoCardsStreamUseCase> {
        every { invoke() } returns openCards
    }
    private val getUnassigned = mock<GetUnassignedWishesStreamUseCase> {
        every { invoke() } returns unassigned
    }
    private val addWish = mock<AddWishUseCase> {
        everySuspend { invoke(any<String>()) } returns Unit
    }
    private val createCard = mock<CreateBingoCardUseCase> {
        everySuspend { invoke(any()) } returns BingoCardId("card-1")
    }
    private val changeTitle = mock<ChangeWishTitleUseCase>(MockMode.autoUnit)
    private val markDone = mock<MarkWishDoneUseCase> {
        everySuspend { invoke(any()) } returns null
    }
    private val markSomeday = mock<MarkWishSomedayUseCase>(MockMode.autoUnit)
    private val restore = mock<RestoreWishUseCase>(MockMode.autoUnit)
    private val delete = mock<DeleteWishUseCase>(MockMode.autoUnit)
    private val closeCard = mock<CloseBingoCardUseCase>(MockMode.autoUnit)
    private val changeLabel = mock<ChangeBingoCardLabelUseCase>(MockMode.autoUnit)
    private val getLastPosition = mock<GetLastHomePositionUseCase> {
        everySuspend { invoke() } returns null
    }
    private val savePosition = mock<SaveHomePositionUseCase>(MockMode.autoUnit)

    @BeforeTest
    fun setUp() {
        Dispatchers.setMain(dispatcher)
    }

    @AfterTest
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `given only the cards have been emitted, then the screen is not loaded`() = runTest(dispatcher) {
        every { getUnassigned.invoke() } returns emptyFlow()
        val vm = viewModel()

        vm.uiState.value.isLoaded.shouldBeFalse()
    }

    @Test
    fun `given the streams have emitted and the last position is known, then the screen is loaded`() = runTest(dispatcher) {
        val vm = viewModel()

        vm.uiState.value.isLoaded.shouldBeTrue()
    }

    @Test
    fun `given the last position is still being read, then the screen is not loaded`() = runTest(dispatcher) {
        everySuspend { getLastPosition.invoke() } calls { awaitCancellation() }
        val vm = viewModel()

        vm.uiState.value.isLoaded.shouldBeFalse()
    }

    @Test
    fun `given the last position is an open card, then the carousel starts on it`() = runTest(dispatcher) {
        openCards.value = listOf(card("c1"), card("c2"))
        everySuspend { getLastPosition.invoke() } returns HomePosition.Card(BingoCardId("c2"))
        val vm = viewModel()

        vm.uiState.value.positionPage shouldBe 1
    }

    @Test
    fun `given the last position is the next card, then the carousel starts on it`() = runTest(dispatcher) {
        openCards.value = listOf(card("c1"), card("c2"))
        everySuspend { getLastPosition.invoke() } returns HomePosition.NextCard
        val vm = viewModel()

        vm.uiState.value.positionPage shouldBe 2
    }

    @Test
    fun `given the last position is a card that has closed, then the carousel starts on the first page`() = runTest(dispatcher) {
        openCards.value = listOf(card("c1"), card("c2"))
        everySuspend { getLastPosition.invoke() } returns HomePosition.Card(BingoCardId("closed"))
        val vm = viewModel()

        vm.uiState.value.positionPage shouldBe 0
    }

    @Test
    fun `given no last position, then the carousel starts on the first page`() = runTest(dispatcher) {
        openCards.value = listOf(card("c1"))
        val vm = viewModel()

        vm.uiState.value.positionPage shouldBe 0
    }

    @Test
    fun `given the carousel rests on a card, when an earlier card closes, then the page follows that card`() = runTest(dispatcher) {
        openCards.value = listOf(card("c1"), card("c2"))
        val vm = viewModel()
        vm.onPositionChange(HomePosition.Card(BingoCardId("c2")))

        openCards.value = listOf(card("c2"))

        vm.uiState.value.positionPage shouldBe 0
    }

    @Test
    fun `given the carousel rests on a card, when it closes, then the card after it takes its place`() = runTest(dispatcher) {
        openCards.value = listOf(card("c1"), card("c2"), card("c3"))
        val vm = viewModel()
        vm.onPositionChange(HomePosition.Card(BingoCardId("c2")))

        openCards.value = listOf(card("c1"), card("c3"))

        vm.uiState.value.position shouldBe HomePosition.Card(BingoCardId("c3"))
    }

    @Test
    fun `given the carousel rests on the last card, when it closes, then the next card takes its place`() = runTest(dispatcher) {
        openCards.value = listOf(card("c1"), card("c2"))
        val vm = viewModel()
        vm.onPositionChange(HomePosition.Card(BingoCardId("c2")))

        openCards.value = listOf(card("c1"))

        vm.uiState.value.position shouldBe HomePosition.NextCard
    }

    @Test
    fun `when the carousel comes to rest, then the position is saved`() = runTest(dispatcher) {
        val vm = viewModel()

        vm.onPositionChange(HomePosition.Card(BingoCardId("c1")))

        verifySuspend(exactly(1)) { savePosition.invoke(HomePosition.Card(BingoCardId("c1"))) }
    }

    @Test
    fun `given the carousel starts on the last position, when it rests there, then nothing is saved`() = runTest(dispatcher) {
        everySuspend { getLastPosition.invoke() } returns HomePosition.NextCard
        val vm = viewModel()

        vm.onPositionChange(HomePosition.NextCard)

        verifySuspend(not) { savePosition.invoke(any()) }
    }

    @Test
    fun `when a new card appears, then no position is saved before it has been shown`() = runTest(dispatcher) {
        everySuspend { getLastPosition.invoke() } returns HomePosition.NextCard
        val vm = viewModel()

        openCards.value = listOf(card("c1"))

        vm.uiState.value.createdCardId shouldBe BingoCardId("c1")
        verifySuspend(not) { savePosition.invoke(any()) }
    }

    @Test
    fun `given the user stayed on the next card, when a new card counts as shown, then the next card is saved`() = runTest(dispatcher) {
        everySuspend { getLastPosition.invoke() } returns HomePosition.NextCard
        val vm = viewModel()
        openCards.value = listOf(card("c1"))

        vm.onCreatedCardShown()

        verifySuspend(exactly(1)) { savePosition.invoke(HomePosition.NextCard) }
    }

    @Test
    fun `given saving a position fails, when the carousel rests elsewhere, then the next one is still saved`() = runTest(dispatcher) {
        everySuspend { savePosition.invoke(HomePosition.NextCard) } throws IllegalStateException("disk full")
        val vm = viewModel()
        vm.onPositionChange(HomePosition.NextCard)

        vm.onPositionChange(HomePosition.Card(BingoCardId("c1")))

        verifySuspend(exactly(1)) { savePosition.invoke(HomePosition.Card(BingoCardId("c1"))) }
    }

    @Test
    fun `given open cards, then they are shown in stream order`() = runTest(dispatcher) {
        val cards = listOf(card("c1"), card("c2"))
        openCards.value = cards
        val vm = viewModel()

        vm.uiState.value.cards shouldBe cards
    }

    @Test
    fun `given fewer than 25 wishes, then the next card is still filling`() = runTest(dispatcher) {
        unassigned.value = unassigned(24)
        val vm = viewModel()

        vm.uiState.value.nextCard.readiness shouldBe NextCardReadiness.Filling
    }

    @Test
    fun `given exactly 25 wishes, then the next card is ready`() = runTest(dispatcher) {
        unassigned.value = unassigned(25)
        val vm = viewModel()

        vm.uiState.value.nextCard.readiness shouldBe NextCardReadiness.Ready
    }

    @Test
    fun `given more than 25 wishes, then the next card is overflowing`() = runTest(dispatcher) {
        unassigned.value = unassigned(26)
        val vm = viewModel()

        vm.uiState.value.nextCard.readiness shouldBe NextCardReadiness.Overflowing
    }

    @Test
    fun `given input with spaces around it, when it is added, then it is saved trimmed`() = runTest(dispatcher) {
        val vm = viewModel()

        vm.onInputChange("  富士山に登る ")
        vm.onAddWish()

        verifySuspend(exactly(1)) { addWish.invoke("富士山に登る") }
    }

    @Test
    fun `when the input is added, then the field is cleared`() = runTest(dispatcher) {
        val vm = viewModel()

        vm.onInputChange("富士山に登る")
        vm.onAddWish()

        vm.uiState.value.nextCard.input shouldBe ""
    }

    @Test
    fun `given blank input, when it is added, then nothing is saved`() = runTest(dispatcher) {
        val vm = viewModel()

        vm.onInputChange("   ")
        vm.onAddWish()

        verifySuspend(not) { addWish.invoke(any<String>()) }
    }

    @Test
    fun `given 25 wishes, when a card is created, then those wishes make the card`() = runTest(dispatcher) {
        val wishes = wishes(25)
        unassigned.value = wishes.map { UnassignedWish(it, hasBeenOnCard = false) }
        val vm = viewModel()

        vm.onCreateCard()

        verifySuspend(exactly(1)) { createCard.invoke(wishes) }
    }

    @Test
    fun `given the cards have been emitted, when a new card appears, then the screen is told to show it`() = runTest(dispatcher) {
        openCards.value = listOf(card("c1"))
        val vm = viewModel()

        openCards.value = listOf(card("c1"), card("c2"))

        vm.uiState.value.createdCardId shouldBe BingoCardId("c2")
    }

    @Test
    fun `given one card, when it closes as another is created, then the screen is told to show the new one`() = runTest(dispatcher) {
        openCards.value = listOf(card("c1"))
        val vm = viewModel()

        openCards.value = listOf(card("c2"))

        vm.uiState.value.createdCardId shouldBe BingoCardId("c2")
    }

    @Test
    fun `given a created card has been shown, when it changes, then it is not asked to show it again`() = runTest(dispatcher) {
        val vm = viewModel()
        openCards.value = listOf(card("c1"))
        vm.onCreatedCardShown()

        openCards.value = listOf(card("c1").copy(label = "2026 夏"))

        vm.uiState.value.createdCardId.shouldBeNull()
    }

    @Test
    fun `given 25 wishes, when a card is created, then the screen waits for the card to appear`() = runTest(dispatcher) {
        unassigned.value = unassigned(25)
        val vm = viewModel()

        vm.onCreateCard()

        vm.uiState.value.createdCardId.shouldBeNull()
    }

    @Test
    fun `given a card is being created, when its wishes leave the list before it appears, then the next card keeps them`() = runTest(dispatcher) {
        val waiting = unassigned(25)
        unassigned.value = waiting
        val vm = viewModel()
        vm.onCreateCard()

        unassigned.value = emptyList()

        vm.uiState.value.nextCard.wishes shouldBe waiting
    }

    @Test
    fun `given a card is being created, when it appears, then the next card is empty`() = runTest(dispatcher) {
        unassigned.value = unassigned(25)
        val vm = viewModel()
        vm.onCreateCard()
        unassigned.value = emptyList()

        openCards.value = listOf(card("card-1"))

        vm.uiState.value.nextCard shouldBe NextCardUiState()
    }

    @Test
    fun `given cards on the first emission, then none of them is to be shown as new`() = runTest(dispatcher) {
        openCards.value = listOf(card("c1"))
        val vm = viewModel()

        vm.uiState.value.createdCardId.shouldBeNull()
    }

    @Test
    fun `given a new card is waiting to be shown, when another card closes, then it is still to be shown`() = runTest(dispatcher) {
        openCards.value = listOf(card("c1"))
        val vm = viewModel()
        openCards.value = listOf(card("c1"), card("c2"))

        openCards.value = listOf(card("c2"))

        vm.uiState.value.createdCardId shouldBe BingoCardId("c2")
    }

    @Test
    fun `given 24 wishes, when a card is created, then nothing happens`() = runTest(dispatcher) {
        unassigned.value = unassigned(24)
        val vm = viewModel()

        vm.onCreateCard()

        verifySuspend(not) { createCard.invoke(any()) }
    }

    @Test
    fun `given 26 wishes, when a card is created, then nothing happens`() = runTest(dispatcher) {
        unassigned.value = unassigned(26)
        val vm = viewModel()

        vm.onCreateCard()

        verifySuspend(not) { createCard.invoke(any()) }
    }

    @Test
    fun `given creation fails, when a card is created, then the next card can be used again`() = runTest(dispatcher) {
        everySuspend { createCard.invoke(any()) } throws IllegalStateException("disk full")
        unassigned.value = unassigned(25)
        val vm = viewModel()

        vm.onCreateCard()

        vm.uiState.value.nextCard.isCreating.shouldBeFalse()
        vm.uiState.value.createdCardId.shouldBeNull()
    }

    @Test
    fun `given creation failed, when a wish is added, then the next card shows it`() = runTest(dispatcher) {
        everySuspend { createCard.invoke(any()) } throws IllegalStateException("already on an open card")
        unassigned.value = unassigned(25)
        val vm = viewModel()
        vm.onCreateCard()

        unassigned.value = unassigned(26)

        vm.uiState.value.nextCard.wishes shouldBe unassigned(26)
    }

    @Test
    fun `given a card is made from the next card, when the next card empties, then its wishes are kept in order`() = runTest(dispatcher) {
        unassigned.value = unassigned(25).reversed()
        val vm = viewModel()
        vm.onCreateCard()

        unassigned.value = emptyList()
        openCards.value = listOf(card("card-1"))

        vm.uiState.value.filledCard?.wishes shouldBe unassigned(25).reversed()
    }

    @Test
    fun `given a created card, when the screen has shown it, then it is not asked to show it again`() = runTest(dispatcher) {
        val vm = viewModel()
        openCards.value = listOf(card("c1"))

        vm.onCreatedCardShown()

        vm.uiState.value.createdCardId.shouldBeNull()
    }

    @Test
    fun `given a card, when it is flipped twice, then it shows its front again`() = runTest(dispatcher) {
        val vm = viewModel()

        vm.onFlipCard(BingoCardId("c1"))
        vm.onFlipCard(BingoCardId("c1"))

        vm.uiState.value.flippedCardIds shouldBe emptySet()
    }

    @Test
    fun `given a wish on the next card, when it is opened, then it offers achieve, someday and delete`() = runTest(dispatcher) {
        val vm = viewModel()

        vm.onWishClick(wishes(1).first(), WishPlace.NextCard(hasBeenOnCard = false))

        vm.uiState.value.sheet?.actions shouldBe listOf(WishAction.Achieve, WishAction.Someday, WishAction.Delete)
    }

    @Test
    fun `given a wish on the next card that has been on a card, when it is opened, then it offers achieve and someday`() = runTest(dispatcher) {
        val vm = viewModel()

        vm.onWishClick(wishes(1).first(), WishPlace.NextCard(hasBeenOnCard = true))

        vm.uiState.value.sheet?.actions shouldBe listOf(WishAction.Achieve, WishAction.Someday)
    }

    @Test
    fun `given a wish on the next card that has been on a card, when delete is chosen, then nothing happens`() = runTest(dispatcher) {
        val vm = viewModel()
        vm.onWishClick(wishes(1).first(), WishPlace.NextCard(hasBeenOnCard = true))

        vm.onWishAction(WishAction.Delete)

        verifySuspend(not) { delete.invoke(any()) }
    }

    @Test
    fun `given a planned wish on a card, when it is opened, then it offers achieve and someday`() = runTest(dispatcher) {
        val vm = viewModel()

        vm.onWishClick(wishes(1).first(), onCard)

        vm.uiState.value.sheet?.actions shouldBe listOf(WishAction.Achieve, WishAction.Someday)
    }

    @Test
    fun `given a done wish on a card, when it is opened, then it only offers undo`() = runTest(dispatcher) {
        val vm = viewModel()

        vm.onWishClick(wish(WishStatus.Done(now)), onCard)

        vm.uiState.value.sheet?.actions shouldBe listOf(WishAction.UndoAchieve)
    }

    @Test
    fun `given a someday wish on a card, when it is opened, then it only offers restore`() = runTest(dispatcher) {
        val vm = viewModel()

        vm.onWishClick(wish(WishStatus.Someday(now)), onCard)

        vm.uiState.value.sheet?.actions shouldBe listOf(WishAction.Restore)
    }

    @Test
    fun `given an open sheet, when achieve is chosen, then the wish is marked done`() = runTest(dispatcher) {
        val wish = wishes(1).first()
        val vm = viewModel()
        vm.onWishClick(wish, onCard)

        vm.onWishAction(WishAction.Achieve)

        verifySuspend(exactly(1)) { markDone.invoke(wish.id) }
    }

    @Test
    fun `given an open sheet, when an action is chosen, then the sheet closes`() = runTest(dispatcher) {
        val vm = viewModel()
        vm.onWishClick(wishes(1).first(), onCard)

        vm.onWishAction(WishAction.Achieve)

        vm.uiState.value.sheet.shouldBeNull()
    }

    @Test
    fun `given a done wish on a card, when delete is chosen, then nothing happens`() = runTest(dispatcher) {
        val wish = wish(WishStatus.Done(now))
        val vm = viewModel()
        vm.onWishClick(wish, onCard)

        vm.onWishAction(WishAction.Delete)

        verifySuspend(not) { delete.invoke(any()) }
    }

    @Test
    fun `given an open sheet, when someday is chosen, then the wish is marked someday`() = runTest(dispatcher) {
        val wish = wishes(1).first()
        val vm = viewModel()
        vm.onWishClick(wish, onCard)

        vm.onWishAction(WishAction.Someday)

        verifySuspend(exactly(1)) { markSomeday.invoke(wish.id) }
    }

    @Test
    fun `given a someday wish, when restore is chosen, then the wish returns to planned`() = runTest(dispatcher) {
        val wish = wish(WishStatus.Someday(now))
        val vm = viewModel()
        vm.onWishClick(wish, onCard)

        vm.onWishAction(WishAction.Restore)

        verifySuspend(exactly(1)) { restore.invoke(wish.id) }
    }

    @Test
    fun `given a wish on the next card, when delete is chosen, then the wish is deleted`() = runTest(dispatcher) {
        val wish = wishes(1).first()
        val vm = viewModel()
        vm.onWishClick(wish, WishPlace.NextCard(hasBeenOnCard = false))

        vm.onWishAction(WishAction.Delete)

        verifySuspend(exactly(1)) { delete.invoke(wish.id) }
    }

    @Test
    fun `given a planned wish on a card, when delete is chosen, then nothing happens`() = runTest(dispatcher) {
        val vm = viewModel()
        vm.onWishClick(wishes(1).first(), onCard)

        vm.onWishAction(WishAction.Delete)

        verifySuspend(not) { delete.invoke(any()) }
    }

    @Test
    fun `given deleting fails, when delete is chosen, then the screen keeps working`() = runTest(dispatcher) {
        everySuspend { delete.invoke(any()) } throws IllegalStateException("still on a card")
        val vm = viewModel()
        vm.onWishClick(wishes(1).first(), WishPlace.NextCard(hasBeenOnCard = false))

        vm.onWishAction(WishAction.Delete)

        vm.uiState.value.sheet.shouldBeNull()
    }

    @Test
    fun `given a done wish, when undo is chosen, then the wish returns to planned`() = runTest(dispatcher) {
        val wish = wish(WishStatus.Done(now))
        val vm = viewModel()
        vm.onWishClick(wish, onCard)

        vm.onWishAction(WishAction.UndoAchieve)

        verifySuspend(exactly(1)) { restore.invoke(wish.id) }
    }

    @Test
    fun `given editing has started, then the input holds the current title`() = runTest(dispatcher) {
        val vm = viewModel()
        vm.onWishClick(wishes(1).first(), onCard)

        vm.onStartEditTitle()

        vm.uiState.value.sheet?.titleInput shouldBe "wish 0"
    }

    @Test
    fun `given a new title with spaces around it, when it is saved, then it is stored trimmed`() = runTest(dispatcher) {
        val wish = wishes(1).first()
        val vm = viewModel()
        vm.onWishClick(wish, onCard)
        vm.onStartEditTitle()
        vm.onTitleInputChange("  富士山に登る ")

        vm.onSaveTitle()

        verifySuspend(exactly(1)) { changeTitle.invoke(wish.id, "富士山に登る") }
    }

    @Test
    fun `given a blank title, when it is saved, then nothing is stored`() = runTest(dispatcher) {
        val vm = viewModel()
        vm.onWishClick(wishes(1).first(), onCard)
        vm.onStartEditTitle()
        vm.onTitleInputChange("   ")

        vm.onSaveTitle()

        verifySuspend(not) { changeTitle.invoke(any(), any()) }
    }

    @Test
    fun `given a card, when close is chosen, then the confirmation is about that card`() = runTest(dispatcher) {
        openCards.value = listOf(card("c1"), card("c2"))
        val vm = viewModel()

        vm.onCloseCardClick(BingoCardId("c2"))

        vm.uiState.value.dialogCard?.id shouldBe BingoCardId("c2")
    }

    @Test
    fun `given the close confirmation, when it is confirmed, then the card is closed`() = runTest(dispatcher) {
        openCards.value = listOf(card("c1"))
        val vm = viewModel()
        vm.onCloseCardClick(BingoCardId("c1"))

        vm.onConfirmClose()

        verifySuspend(exactly(1)) { closeCard.invoke(BingoCardId("c1")) }
    }

    @Test
    fun `given the close confirmation, when it is confirmed, then the confirmation goes away`() = runTest(dispatcher) {
        openCards.value = listOf(card("c1"))
        val vm = viewModel()
        vm.onCloseCardClick(BingoCardId("c1"))

        vm.onConfirmClose()

        vm.uiState.value.cardDialog.shouldBeNull()
    }

    @Test
    fun `given the close confirmation, when it is dismissed, then the card stays open`() = runTest(dispatcher) {
        openCards.value = listOf(card("c1"))
        val vm = viewModel()
        vm.onCloseCardClick(BingoCardId("c1"))

        vm.onDismissCardDialog()

        verifySuspend(not) { closeCard.invoke(any()) }
    }

    @Test
    fun `given closing fails, when close is confirmed, then the screen keeps working`() = runTest(dispatcher) {
        everySuspend { closeCard.invoke(any()) } throws IllegalStateException("already closed")
        openCards.value = listOf(card("c1"))
        val vm = viewModel()
        vm.onCloseCardClick(BingoCardId("c1"))

        vm.onConfirmClose()

        vm.uiState.value.cardDialog.shouldBeNull()
    }

    @Test
    fun `given the close confirmation, when it is confirmed, then the screen is told to show the closed card`() = runTest(dispatcher) {
        openCards.value = listOf(card("c1"))
        val vm = viewModel()
        vm.onCloseCardClick(BingoCardId("c1"))

        vm.onConfirmClose()

        vm.uiState.value.cardToArchive shouldBe BingoCardId("c1")
    }

    @Test
    fun `given closing fails, when close is confirmed, then no card is to be shown as closed`() = runTest(dispatcher) {
        everySuspend { closeCard.invoke(any()) } throws IllegalStateException("disk full")
        openCards.value = listOf(card("c1"))
        val vm = viewModel()
        vm.onCloseCardClick(BingoCardId("c1"))

        vm.onConfirmClose()

        vm.uiState.value.cardToArchive.shouldBeNull()
    }

    @Test
    fun `given the close confirmation, when the card leaves the open cards, then it keeps its page`() = runTest(dispatcher) {
        everySuspend { closeCard.invoke(any()) } calls { openCards.value = emptyList() }
        openCards.value = listOf(card("c1"))
        val vm = viewModel()
        vm.onCloseCardClick(BingoCardId("c1"))

        vm.onConfirmClose()

        vm.uiState.value.cards.map { it.id.value } shouldBe listOf("c1")
    }

    @Test
    fun `given a flipped card, when its close is confirmed, then its front is shown`() = runTest(dispatcher) {
        openCards.value = listOf(card("c1"))
        val vm = viewModel()
        vm.onFlipCard(BingoCardId("c1"))
        vm.onCloseCardClick(BingoCardId("c1"))

        vm.onConfirmClose()

        vm.uiState.value.flippedCardIds shouldBe emptySet()
    }

    @Test
    fun `given closing fails, when close is confirmed, then the card can be used again`() = runTest(dispatcher) {
        everySuspend { closeCard.invoke(any()) } throws IllegalStateException("disk full")
        openCards.value = listOf(card("c1"))
        val vm = viewModel()
        vm.onCloseCardClick(BingoCardId("c1"))

        vm.onConfirmClose()

        vm.uiState.value.isClosing.shouldBeFalse()
    }

    @Test
    fun `given the last slot of a card, when it is achieved, then the screen is told to show the closed card`() = runTest(dispatcher) {
        everySuspend { markDone.invoke(any()) } returns BingoCardId("c1")
        val vm = viewModel()
        vm.onWishClick(wishes(1).first(), onCard)

        vm.onWishAction(WishAction.Achieve)

        vm.uiState.value.cardToArchive shouldBe BingoCardId("c1")
    }

    @Test
    fun `given a card closes elsewhere, then no card is to be shown as closed`() = runTest(dispatcher) {
        openCards.value = listOf(card("c1"))
        val vm = viewModel()

        openCards.value = emptyList()

        vm.uiState.value.cardToArchive.shouldBeNull()
    }

    @Test
    fun `given a closed card has been shown, then it is not asked to show it again`() = runTest(dispatcher) {
        openCards.value = listOf(card("c1"))
        val vm = viewModel()
        vm.onCloseCardClick(BingoCardId("c1"))
        vm.onConfirmClose()

        vm.onClosedCardShown()

        vm.uiState.value.cardToArchive.shouldBeNull()
    }

    @Test
    fun `given a row with one slot left, when its wish is achieved, then that row is celebrated`() = runTest(dispatcher) {
        openCards.value = listOf(card("c1", marked = 0..3))
        val vm = viewModel()
        vm.onWishClick(wishes(25)[4], onCard)

        vm.onWishAction(WishAction.Achieve)

        vm.uiState.value.bingo?.lines shouldBe listOf(BingoLine((0..4).toList()))
    }

    @Test
    fun `given a completed row, when a column is completed, then only the column is celebrated`() = runTest(dispatcher) {
        openCards.value = listOf(card("c1", marked = (0..5) + 10 + 15))
        val vm = viewModel()
        vm.onWishClick(wishes(25)[20], onCard)

        vm.onWishAction(WishAction.Achieve)

        vm.uiState.value.bingo?.lines shouldBe listOf(BingoLine(listOf(0, 5, 10, 15, 20)))
    }

    @Test
    fun `given a wish that completes no line, when it is achieved, then nothing is celebrated`() = runTest(dispatcher) {
        openCards.value = listOf(card("c1", marked = 0..2))
        val vm = viewModel()
        vm.onWishClick(wishes(25)[4], onCard)

        vm.onWishAction(WishAction.Achieve)

        vm.uiState.value.bingo.shouldBeNull()
    }

    @Test
    fun `given a flipped card, when a line is completed, then its front is shown`() = runTest(dispatcher) {
        openCards.value = listOf(card("c1", marked = 0..3))
        val vm = viewModel()
        vm.onFlipCard(BingoCardId("c1"))
        vm.onWishClick(wishes(25)[4], onCard)

        vm.onWishAction(WishAction.Achieve)

        vm.uiState.value.flippedCardIds shouldBe emptySet()
    }

    @Test
    fun `given storing the wish fails, when a line would be completed, then nothing is celebrated`() = runTest(dispatcher) {
        everySuspend { markDone.invoke(any()) } throws IllegalStateException("disk full")
        openCards.value = listOf(card("c1", marked = 0..3))
        val vm = viewModel()
        vm.onWishClick(wishes(25)[4], onCard)

        vm.onWishAction(WishAction.Achieve)

        vm.uiState.value.bingo.shouldBeNull()
    }

    @Test
    fun `given the last slot closes a card, when it leaves the open cards, then it keeps its page while celebrated`() = runTest(dispatcher) {
        val vm = achieveLastSlot()

        vm.uiState.value.cards.map { it.id.value } shouldBe listOf("c1", "c2")
    }

    @Test
    fun `given the last slot closes a card, when it is still celebrated, then it is not to be shown as closed yet`() = runTest(dispatcher) {
        val vm = achieveLastSlot()

        vm.uiState.value.cardToArchive.shouldBeNull()
    }

    @Test
    fun `given the last slot closes a card, when the celebration ends, then the screen is told to show the closed card`() = runTest(dispatcher) {
        val vm = achieveLastSlot()

        vm.onBingoDismissed()

        vm.uiState.value.cardToArchive shouldBe BingoCardId("c1")
    }

    @Test
    fun `given the last slot closes a card, when it is still celebrated, then the carousel starts on it`() = runTest(dispatcher) {
        val vm = achieveLastSlot()

        vm.onPositionChange(HomePosition.NextCard)

        vm.uiState.value.positionPage shouldBe 0
    }

    @Test
    fun `given the carousel rests on a closed card, when it has been shown, then the next one takes its place`() = runTest(dispatcher) {
        val vm = achieveLastSlot()
        vm.onBingoDismissed()
        vm.onPositionChange(HomePosition.Card(BingoCardId("c1")))

        vm.onClosedCardShown()

        vm.uiState.value.position shouldBe HomePosition.Card(BingoCardId("c2"))
    }

    @Test
    fun `given a closed card on its page, when it has been shown, then it leaves the carousel`() = runTest(dispatcher) {
        val vm = achieveLastSlot()
        vm.onBingoDismissed()

        vm.onClosedCardShown()

        vm.uiState.value.cards.map { it.id.value } shouldBe listOf("c2")
    }

    @Test
    fun `given a dialog is up, when its card is closed elsewhere, then the dialog goes away`() = runTest(dispatcher) {
        openCards.value = listOf(card("c1"))
        val vm = viewModel()
        vm.onCloseCardClick(BingoCardId("c1"))

        openCards.value = emptyList()

        vm.uiState.value.cardDialog.shouldBeNull()
    }

    @Test
    fun `given a dialog is up, when another card changes, then the dialog stays`() = runTest(dispatcher) {
        openCards.value = listOf(card("c1"), card("c2"))
        val vm = viewModel()
        vm.onCloseCardClick(BingoCardId("c1"))

        openCards.value = listOf(card("c1"), card("c2").copy(label = "2026 冬"))

        vm.uiState.value.cardDialog shouldBe CardDialog.CloseConfirm(BingoCardId("c1"))
    }

    @Test
    fun `given a label is being typed, when the cards are emitted again, then the input survives`() = runTest(dispatcher) {
        openCards.value = listOf(card("c1"))
        val vm = viewModel()
        vm.onEditLabelClick(BingoCardId("c1"))
        vm.onLabelInputChange("2026 夏")

        openCards.value = listOf(card("c1"), card("c2"))

        (vm.uiState.value.cardDialog as CardDialog.EditLabel).input shouldBe "2026 夏"
    }

    @Test
    fun `given a card with a label, when it is edited, then the current label is offered`() = runTest(dispatcher) {
        openCards.value = listOf(card("c1").copy(label = "2026 夏"))
        val vm = viewModel()

        vm.onEditLabelClick(BingoCardId("c1"))

        (vm.uiState.value.cardDialog as CardDialog.EditLabel).input shouldBe "2026 夏"
    }

    @Test
    fun `given a card without a label, when it is edited, then the input starts empty`() = runTest(dispatcher) {
        openCards.value = listOf(card("c1"))
        val vm = viewModel()

        vm.onEditLabelClick(BingoCardId("c1"))

        (vm.uiState.value.cardDialog as CardDialog.EditLabel).input shouldBe ""
    }

    @Test
    fun `given a card, when the label is saved, then the card gets that label`() = runTest(dispatcher) {
        openCards.value = listOf(card("c1"))
        val vm = viewModel()
        vm.onEditLabelClick(BingoCardId("c1"))

        vm.onLabelInputChange("2026 夏")
        vm.onSaveLabel()

        verifySuspend(exactly(1)) { changeLabel.invoke(BingoCardId("c1"), "2026 夏") }
    }

    @Test
    fun `given the label is cleared, when it is saved, then the card is told to drop it`() = runTest(dispatcher) {
        openCards.value = listOf(card("c1").copy(label = "2026 夏"))
        val vm = viewModel()
        vm.onEditLabelClick(BingoCardId("c1"))

        vm.onLabelInputChange("")
        vm.onSaveLabel()

        verifySuspend(exactly(1)) { changeLabel.invoke(BingoCardId("c1"), "") }
    }

    @Test
    fun `given a label longer than the header holds, when it is typed, then the rest is dropped`() = runTest(dispatcher) {
        openCards.value = listOf(card("c1"))
        val vm = viewModel()
        vm.onEditLabelClick(BingoCardId("c1"))

        vm.onLabelInputChange("あ".repeat(40))

        (vm.uiState.value.cardDialog as CardDialog.EditLabel).input.length shouldBe 30
    }

    @Test
    fun `given the close confirmation, when a label is typed, then nothing changes`() = runTest(dispatcher) {
        openCards.value = listOf(card("c1"))
        val vm = viewModel()
        vm.onCloseCardClick(BingoCardId("c1"))

        vm.onLabelInputChange("2026 夏")

        vm.uiState.value.cardDialog shouldBe CardDialog.CloseConfirm(BingoCardId("c1"))
    }

    private val now = Instant.fromEpochMilliseconds(0)
    private val onCard = WishPlace.Card(BingoCardId("c1"), number = 1)

    /** Of two cards, the first one gets its last slot marked, and closes. */
    private fun achieveLastSlot(): HomeViewModel {
        everySuspend { markDone.invoke(any()) } calls {
            openCards.value = listOf(card("c2", number = 2))
            BingoCardId("c1")
        }
        openCards.value = listOf(card("c1", marked = 0..23), card("c2", number = 2))
        return viewModel().apply {
            onWishClick(wishes(25)[24], onCard)
            onWishAction(WishAction.Achieve)
        }
    }

    private fun viewModel() = HomeViewModel(
        getOpenCards,
        getUnassigned,
        addWish,
        createCard,
        changeTitle,
        markDone,
        markSomeday,
        restore,
        delete,
        closeCard,
        changeLabel,
        getLastPosition,
        savePosition,
    )

    private fun wish(status: WishStatus): Wish = wishes(1).first().copy(status = status)

    private fun card(id: String, number: Int = 1, marked: Iterable<Int> = emptyList()): BingoCard = BingoCard(
        id = BingoCardId(id),
        number = number,
        label = null,
        createdAt = Instant.fromEpochMilliseconds(0),
        closedAt = null,
        slots = wishes(BingoCard.SLOT_COUNT).mapIndexed { position, wish ->
            val status = if (position in marked) SlotStatus.Marked(Instant.fromEpochMilliseconds(0)) else SlotStatus.Unmarked
            BingoSlot(position = position, wish = wish, status = status)
        },
    )

    private fun unassigned(count: Int): List<UnassignedWish> =
        wishes(count).map { UnassignedWish(it, hasBeenOnCard = false) }

    private fun wishes(count: Int): List<Wish> = List(count) { index ->
        Wish(
            id = WishId("w$index"),
            title = "wish $index",
            status = WishStatus.Planned(Instant.fromEpochMilliseconds(index.toLong())),
            createdAt = Instant.fromEpochMilliseconds(index.toLong()),
        )
    }
}
