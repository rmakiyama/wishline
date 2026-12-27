package com.rmakiyama.wishline.data

import app.cash.turbine.test
import com.rmakiyama.wishline.domain.BingoCardLayout
import com.rmakiyama.wishline.domain.Wish
import com.rmakiyama.wishline.domain.WishId
import com.rmakiyama.wishline.domain.WishStatus
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.collections.shouldNotContain
import io.kotest.matchers.shouldBe
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import java.sql.SQLException
import kotlin.test.Test
import kotlin.test.assertFailsWith

class SQLDelightWishRepositoryTest {

    private val database = inMemoryDatabase()
    private val repository = SQLDelightWishRepository(database)
    private val cards = SQLDelightBingoCardRepository(database)

    @Test
    fun `when a wish is added, then it is stored as planned`() = runTest {
        repository.add(listOf(wish("w1", "京都ひとり旅")))

        val stored = repository.getWishesStream().first().single()
        stored.title shouldBe "京都ひとり旅"
        stored.status shouldBe WishStatus.Planned(at(1))
    }

    @Test
    fun `when a wish is added, then its title opens the title history`() = runTest {
        repository.add(listOf(wish("w1", "京都ひとり旅")))

        titleHistory("w1") shouldContainExactly listOf("京都ひとり旅")
    }

    @Test
    fun `when a wish is added, then planned opens the status history`() = runTest {
        repository.add(listOf(wish("w1", "京都ひとり旅")))

        statusHistory("w1") shouldContainExactly listOf("PLANNED")
    }

    @Test
    fun `given a batch holding a duplicate, when it is added, then none of it is written`() = runTest {
        repository.add(listOf(wish("w1", "already there")))

        assertFailsWith<SQLException> {
            repository.add(listOf(wish("w2", "new"), wish("w1", "duplicate")))
        }

        repository.getWishesStream().first().map { it.id.value } shouldContainExactly listOf("w1")
        titleHistory("w2") shouldBe emptyList()
    }

    @Test
    fun `when the title is changed, then the wish shows the new title`() = runTest {
        repository.add(listOf(wish("w1", "京都")))

        repository.changeTitle(WishId("w1"), "京都ひとり旅", at(5))

        repository.getWishesStream().first().single().title shouldBe "京都ひとり旅"
    }

    @Test
    fun `when the title is changed, then the title history keeps both`() = runTest {
        repository.add(listOf(wish("w1", "京都")))

        repository.changeTitle(WishId("w1"), "京都ひとり旅", at(5))

        titleHistory("w1") shouldContainExactly listOf("京都", "京都ひとり旅")
    }

    @Test
    fun `when the status changes repeatedly, then the history keeps every change in order`() = runTest {
        repository.add(listOf(wish("w1", "a")))

        changeStatusThreeTimes()

        statusHistory("w1") shouldContainExactly listOf("PLANNED", "DONE", "PLANNED", "SOMEDAY")
    }

    @Test
    fun `given two changes in the same millisecond, when reading the history, then insertion order is kept`() = runTest {
        repository.add(listOf(wish("w1", "a")))

        repository.changeStatus(WishId("w1"), WishStatus.Done(at(2)))
        repository.changeStatus(WishId("w1"), WishStatus.Planned(at(2)))

        statusHistory("w1") shouldContainExactly listOf("PLANNED", "DONE", "PLANNED")
    }

    @Test
    fun `when the status changes repeatedly, then the wish shows the newest one`() = runTest {
        repository.add(listOf(wish("w1", "a")))

        changeStatusThreeTimes()

        repository.getWishesStream().first().single().status shouldBe WishStatus.Someday(at(4))
    }

    @Test
    fun `given a wish that was never placed, when it is deleted, then it is gone`() = runTest {
        repository.add(listOf(wish("w1", "a")))

        repository.delete(WishId("w1"), at(2))

        repository.getWishesStream().first() shouldBe emptyList()
    }

    @Test
    fun `given a wish that was never placed, when it is deleted, then its history is gone`() = runTest {
        repository.add(listOf(wish("w1", "a")))

        repository.delete(WishId("w1"), at(2))

        titleHistory("w1") shouldBe emptyList()
        statusHistory("w1") shouldBe emptyList()
    }

    @Test
    fun `given a wish back from a closed card, when it is deleted, then the next card no longer offers it`() = runTest {
        givenAnOpenCard("c1", givenWishes(25))
        cards.close(cardId("c1"), at(3))

        repository.delete(WishId("w0"), at(4))

        repository.getUnassignedWishesStream().first().map { it.id.value } shouldContainExactly
            (1..24).map { "w$it" }
    }

    @Test
    fun `given a wish back from a closed card, when it is deleted, then it is no longer listed`() = runTest {
        givenAnOpenCard("c1", givenWishes(25))
        cards.close(cardId("c1"), at(3))

        repository.delete(WishId("w0"), at(4))

        repository.getWishesStream().first().map { it.id.value } shouldNotContain "w0"
    }

    @Test
    fun `given a wish on an open card, when it is deleted, then the delete fails`() = runTest {
        givenAnOpenCard("c1", givenWishes(25))

        assertFailsWith<IllegalStateException> { repository.delete(WishId("w0"), at(3)) }
    }

    @Test
    fun `given a wish done on a closed card, when it is deleted, then the delete fails`() = runTest {
        givenAnOpenCard("c1", givenWishes(25))
        repository.changeStatus(WishId("w0"), WishStatus.Done(at(3)))
        cards.close(cardId("c1"), at(4))

        assertFailsWith<IllegalStateException> { repository.delete(WishId("w0"), at(5)) }
    }

    @Test
    fun `given a someday wish, when it is deleted, then the delete fails`() = runTest {
        repository.add(listOf(wish("w1", "a")))
        repository.changeStatus(WishId("w1"), WishStatus.Someday(at(2)))

        assertFailsWith<IllegalStateException> { repository.delete(WishId("w1"), at(3)) }
    }

    @Test
    fun `given wishes added in order, when listing the next card, then they keep that order`() = runTest {
        givenWishes(3)

        repository.getUnassignedWishesStream().first().map { it.id.value } shouldContainExactly
            listOf("w0", "w1", "w2")
    }

    @Test
    fun `given a wish on an open card, when listing the next card, then it is not offered`() = runTest {
        val placed = givenWishes(26)

        givenAnOpenCard("c1", placed.take(25))

        repository.getUnassignedWishesStream().first().map { it.id.value } shouldContainExactly
            listOf("w25")
    }

    @Test
    fun `given the next card is observed, when a card is closed, then it emits again`() = runTest {
        val placed = givenWishes(25)
        givenAnOpenCard("c1", placed)

        repository.getUnassignedWishesStream().test {
            awaitItem() shouldBe emptyList()

            cards.close(cardId("c1"), at(3))

            awaitItem().map { it.id.value } shouldContainExactly placed.map { it.id.value }
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `given a card about to be closed, then what it says it hands back is what comes back`() = runTest {
        val placed = givenWishes(25)
        givenAnOpenCard("c1", placed)
        repository.changeStatus(placed[0].id, WishStatus.Done(at(3)))
        repository.changeStatus(placed[1].id, WishStatus.Someday(at(3)))
        val card = cards.getOpenCardsStream().first().single()

        cards.close(cardId("c1"), at(4))

        repository.getUnassignedWishesStream().first().map { it.id } shouldContainExactly
            card.wishesReturningOnClose().map { it.id }
    }

    private suspend fun changeStatusThreeTimes() {
        repository.changeStatus(WishId("w1"), WishStatus.Done(at(2)))
        repository.changeStatus(WishId("w1"), WishStatus.Planned(at(3)))
        repository.changeStatus(WishId("w1"), WishStatus.Someday(at(4)))
    }

    private suspend fun givenWishes(count: Int): List<Wish> =
        wishes(count).also { repository.add(it) }

    private suspend fun givenAnOpenCard(id: String, placed: List<Wish>) {
        cards.create(cardId(id), BingoCardLayout.of(placed), at(2))
    }

    private fun titleHistory(wishId: String) =
        database.wishTitleChangeQueries.selectByWish(wishId).executeAsList().map { it.title }

    private fun statusHistory(wishId: String) =
        database.wishStatusChangeQueries.selectByWish(wishId).executeAsList().map { it.status }
}
