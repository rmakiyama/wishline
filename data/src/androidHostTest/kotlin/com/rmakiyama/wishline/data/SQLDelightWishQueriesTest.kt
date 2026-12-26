package com.rmakiyama.wishline.data

import app.cash.turbine.test
import com.rmakiyama.wishline.domain.BingoCardLayout
import com.rmakiyama.wishline.domain.Wish
import com.rmakiyama.wishline.domain.WishId
import com.rmakiyama.wishline.domain.WishStatus
import io.kotest.matchers.booleans.shouldBeFalse
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.collections.shouldContainOnly
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.shouldBe
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlin.test.Test

class SQLDelightWishQueriesTest {

    private val database = inMemoryDatabase()
    private val wishRepository = SQLDelightWishRepository(database)
    private val cardRepository = SQLDelightBingoCardRepository(database)
    private val queries = SQLDelightWishQueries(database)

    @Test
    fun `given wishes added in order, when listing the pool, then the newest comes first`() = runTest {
        givenWishes(3)

        queries.getPooledWishesStream().first().map { it.wish.id.value } shouldContainExactly
            listOf("w2", "w1", "w0")
    }

    @Test
    fun `given a wish on an open card, when listing the pool, then it carries that card number`() = runTest {
        val placed = givenWishes(25)
        givenAnOpenCard("c1", placed)

        queries.getPooledWishesStream().first().map { it.openCardNumber } shouldContainOnly listOf(1)
    }

    @Test
    fun `given a wish on no card, when listing the pool, then it has no card number`() = runTest {
        givenWishes(1)

        queries.getPooledWishesStream().first().single().openCardNumber.shouldBeNull()
    }

    @Test
    fun `given wishes moved from a closed card to a new one, when listing the pool, then each is listed once under the open card`() = runTest {
        val placed = givenWishes(25)
        givenAnOpenCard("c1", placed)
        cardRepository.close(cardId("c1"), at(3))
        givenAnOpenCard("c2", placed)

        val pooled = queries.getPooledWishesStream().first()

        pooled.map { it.wish.id.value to it.openCardNumber } shouldContainExactly
            placed.reversed().map { it.id.value to 2 }
    }

    @Test
    fun `given done and someday wishes, when listing the pool, then they are listed too`() = runTest {
        val placed = givenWishes(2)
        wishRepository.changeStatus(placed[0].id, WishStatus.Done(at(3)))
        wishRepository.changeStatus(placed[1].id, WishStatus.Someday(at(4)))

        queries.getPooledWishesStream().first().map { it.wish.status } shouldContainExactly
            listOf(WishStatus.Someday(at(4)), WishStatus.Done(at(3)))
    }

    @Test
    fun `given wishes back from a closed card next to a new one, when listing the pool, then only the returned ones have been on a card`() = runTest {
        givenAnOpenCard("c1", givenWishes(25))
        cardRepository.close(cardId("c1"), at(3))
        wishRepository.add(listOf(wish("new", "new")))

        queries.getPooledWishesStream().first().filterNot { it.hasBeenOnCard }
            .map { it.wish.id.value } shouldContainExactly listOf("new")
    }

    @Test
    fun `given a card closed with one wish done, when listing the pool, then only that one is marked on a closed card`() = runTest {
        givenAnOpenCard("c1", givenWishes(25))
        wishRepository.changeStatus(WishId("w0"), WishStatus.Done(at(3)))
        cardRepository.close(cardId("c1"), at(4))
        wishRepository.changeStatus(WishId("w1"), WishStatus.Done(at(5)))

        queries.getPooledWishesStream().first().filter { it.isMarkedOnClosedCard }
            .map { it.wish.id.value } shouldContainExactly listOf("w0")
    }

    @Test
    fun `given a wish left undone on a closed card, when it is done on the next one, then it is not marked on a closed card`() = runTest {
        val placed = givenWishes(25)
        givenAnOpenCard("c1", placed)
        cardRepository.close(cardId("c1"), at(3))
        givenAnOpenCard("c2", placed)
        wishRepository.changeStatus(WishId("w0"), WishStatus.Done(at(4)))

        queries.getPooledWishesStream().first().filter { it.isMarkedOnClosedCard }.shouldBeEmpty()
    }

    @Test
    fun `given a wish done on an open card, when listing the pool, then it is not marked on a closed card`() = runTest {
        givenAnOpenCard("c1", givenWishes(25))
        wishRepository.changeStatus(WishId("w0"), WishStatus.Done(at(3)))

        queries.getPooledWishesStream().first().filter { it.isMarkedOnClosedCard }.shouldBeEmpty()
    }

    @Test
    fun `given the pool is observed, when a card is created and closed, then the card numbers follow`() = runTest {
        val placed = givenWishes(25)

        queries.getPooledWishesStream().test {
            awaitItem().first().openCardNumber.shouldBeNull()

            givenAnOpenCard("c1", placed)
            awaitItem().first().openCardNumber shouldBe 1

            cardRepository.close(cardId("c1"), at(3))
            awaitItem().first().openCardNumber.shouldBeNull()
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `given wishes added in order, when listing the next card, then they keep that order`() = runTest {
        givenWishes(3)

        queries.getUnassignedWishesStream().first().map { it.wish.id.value } shouldContainExactly
            listOf("w0", "w1", "w2")
    }

    @Test
    fun `given a wish on an open card, when listing the next card, then it is not offered`() = runTest {
        val placed = givenWishes(26)

        givenAnOpenCard("c1", placed.take(25))

        queries.getUnassignedWishesStream().first().map { it.wish.id.value } shouldContainExactly
            listOf("w25")
    }

    @Test
    fun `given a wish that was never placed, when listing the next card, then it has not been on a card`() = runTest {
        givenWishes(1)

        queries.getUnassignedWishesStream().first().single().hasBeenOnCard.shouldBeFalse()
    }

    @Test
    fun `given wishes back from a closed card next to a new one, when listing the next card, then only the returned ones have been on a card`() = runTest {
        val placed = givenWishes(26)
        givenAnOpenCard("c1", placed.take(25))
        cardRepository.close(cardId("c1"), at(3))

        val onCard = queries.getUnassignedWishesStream().first()
            .filter { it.hasBeenOnCard }
            .map { it.wish.id.value }

        onCard shouldContainExactly placed.take(25).map { it.id.value }
    }

    @Test
    fun `given the next card is observed, when a card is closed, then it emits again`() = runTest {
        val placed = givenWishes(25)
        givenAnOpenCard("c1", placed)

        queries.getUnassignedWishesStream().test {
            awaitItem() shouldBe emptyList()

            cardRepository.close(cardId("c1"), at(3))

            awaitItem().map { it.wish.id.value } shouldContainExactly placed.map { it.id.value }
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `given a card about to be closed, then what it says it hands back is what comes back`() = runTest {
        val placed = givenWishes(25)
        givenAnOpenCard("c1", placed)
        wishRepository.changeStatus(placed[0].id, WishStatus.Done(at(3)))
        wishRepository.changeStatus(placed[1].id, WishStatus.Someday(at(3)))
        val card = cardRepository.getOpenCardsStream().first().single()

        cardRepository.close(cardId("c1"), at(4))

        queries.getUnassignedWishesStream().first().map { it.wish.id } shouldContainExactly
            card.wishesReturningOnClose().map { it.id }
    }

    @Test
    fun `given one slot still unmarked, when asking for the fully marked card, then there is none`() = runTest {
        val placed = givenWishes(25)
        givenAnOpenCard("c1", placed)
        placed.drop(1).forEach { wishRepository.changeStatus(it.id, WishStatus.Done(at(3))) }

        queries.fullyMarkedOpenCardId(placed.first().id).shouldBeNull()
    }

    @Test
    fun `given every slot marked, when asking for the fully marked card, then it is that card`() = runTest {
        val placed = givenWishes(25)
        givenAnOpenCard("c1", placed)
        placed.forEach { wishRepository.changeStatus(it.id, WishStatus.Done(at(3))) }

        queries.fullyMarkedOpenCardId(placed.first().id) shouldBe cardId("c1")
    }

    @Test
    fun `given a someday wish among done ones, when asking for the fully marked card, then there is none`() = runTest {
        val placed = givenWishes(25)
        givenAnOpenCard("c1", placed)
        placed.drop(1).forEach { wishRepository.changeStatus(it.id, WishStatus.Done(at(3))) }
        wishRepository.changeStatus(placed.first().id, WishStatus.Someday(at(3)))

        queries.fullyMarkedOpenCardId(placed.first().id).shouldBeNull()
    }

    @Test
    fun `given a closed card, when asking for the fully marked card, then there is none`() = runTest {
        val placed = givenWishes(25)
        givenAnOpenCard("c1", placed)
        placed.forEach { wishRepository.changeStatus(it.id, WishStatus.Done(at(3))) }
        cardRepository.close(cardId("c1"), at(4))

        queries.fullyMarkedOpenCardId(placed.first().id).shouldBeNull()
    }

    private suspend fun givenWishes(count: Int): List<Wish> =
        wishes(count).also { wishRepository.add(it) }

    private suspend fun givenAnOpenCard(id: String, placed: List<Wish>) {
        cardRepository.create(cardId(id), BingoCardLayout.of(placed), at(2))
    }
}
