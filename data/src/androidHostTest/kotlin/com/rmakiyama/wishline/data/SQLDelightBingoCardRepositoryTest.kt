package com.rmakiyama.wishline.data

import app.cash.turbine.test
import com.rmakiyama.wishline.domain.BingoCardLayout
import com.rmakiyama.wishline.domain.SlotStatus
import com.rmakiyama.wishline.domain.Wish
import com.rmakiyama.wishline.domain.WishId
import com.rmakiyama.wishline.domain.WishStatus
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.shouldBe
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertFailsWith

class SQLDelightBingoCardRepositoryTest {

    private val database = inMemoryDatabase()
    private val wishRepository = SQLDelightWishRepository(database)
    private val cardRepository = SQLDelightBingoCardRepository(database)

    @Test
    fun `given a layout, when a card is created, then its slots follow that order`() = runTest {
        val placed = givenWishes(25)

        cardRepository.create(cardId("c1"), BingoCardLayout.of(placed), at(2))

        val card = cardRepository.getOpenCardsStream().first().single()
        card.slots.map { it.position } shouldContainExactly (0 until 25).toList()
        card.slots.map { it.wish.id.value } shouldContainExactly placed.map { it.id.value }
    }

    @Test
    fun `when the first card is created, then it is numbered one`() = runTest {
        val placed = givenWishes(25)

        cardRepository.create(cardId("c1"), BingoCardLayout.of(placed), at(2))

        cardRepository.getOpenCardsStream().first().single().number shouldBe 1
    }

    @Test
    fun `given a closed card, when the next one is created, then it takes the following number`() = runTest {
        val placed = givenWishes(25)
        givenAnOpenCard("c1", placed)
        cardRepository.close(cardId("c1"), at(3))

        cardRepository.create(cardId("c2"), BingoCardLayout.of(placed), at(4))

        cardRepository.getOpenCardsStream().first().single().number shouldBe 2
    }

    @Test
    fun `given a wish on an open card, when it is marked done, then its slot is marked`() = runTest {
        givenAnOpenCard("c1", givenWishes(25))

        wishRepository.changeStatus(WishId("w0"), WishStatus.Done(at(3)))

        cardRepository.getOpenCardsStream().first().single()
            .slots.first().status shouldBe SlotStatus.Marked(at(3))
    }

    @Test
    fun `given a marked slot, when its wish is taken back from done, then the slot is unmarked again`() = runTest {
        givenAnOpenCard("c1", givenWishes(25))
        wishRepository.changeStatus(WishId("w0"), WishStatus.Done(at(3)))

        wishRepository.changeStatus(WishId("w0"), WishStatus.Planned(at(4)))

        cardRepository.getOpenCardsStream().first().single()
            .slots.first().status shouldBe SlotStatus.Unmarked
    }

    @Test
    fun `given a marked slot, when its wish moves to someday, then the slot is unmarked again`() = runTest {
        givenAnOpenCard("c1", givenWishes(25))
        wishRepository.changeStatus(WishId("w0"), WishStatus.Done(at(3)))

        wishRepository.changeStatus(WishId("w0"), WishStatus.Someday(at(4)))

        cardRepository.getOpenCardsStream().first().single()
            .slots.first().status shouldBe SlotStatus.Unmarked
    }

    @Test
    fun `given a wish on an open card, when it is marked done, then the event records that card`() = runTest {
        givenAnOpenCard("c1", givenWishes(25))

        wishRepository.changeStatus(WishId("w0"), WishStatus.Done(at(3)))

        database.wishStatusChangeQueries.selectByWish("w0").executeAsList()
            .last().bingo_card_id shouldBe "c1"
    }

    @Test
    fun `when a card is closed, then only its planned wishes return to the next card`() = runTest {
        givenAnOpenCard("c1", givenWishes(25))
        wishRepository.changeStatus(WishId("w0"), WishStatus.Done(at(3)))
        wishRepository.changeStatus(WishId("w1"), WishStatus.Someday(at(3)))

        cardRepository.close(cardId("c1"), at(4))

        wishRepository.getUnassignedWishesStream().first().map { it.id.value } shouldContainExactly
            (2 until 25).map { "w$it" }
    }

    @Test
    fun `when a card is closed, then it leaves the open cards`() = runTest {
        givenAnOpenCard("c1", givenWishes(25))

        cardRepository.close(cardId("c1"), at(4))

        cardRepository.getOpenCardsStream().first() shouldBe emptyList()
    }

    @Test
    fun `given two closed cards, then the last one closed comes first`() = runTest {
        val placed = givenWishes(50)
        givenAnOpenCard("c1", placed.take(25))
        givenAnOpenCard("c2", placed.drop(25))

        cardRepository.close(cardId("c2"), at(3))
        cardRepository.close(cardId("c1"), at(4))

        cardRepository.getClosedCardsStream().first().map { it.id.value } shouldContainExactly listOf("c1", "c2")
    }

    @Test
    fun `given a closed card, when one of its wishes is marked done later, then its slot stays unmarked`() = runTest {
        givenAnOpenCard("c1", givenWishes(25))
        cardRepository.close(cardId("c1"), at(3))

        wishRepository.changeStatus(WishId("w0"), WishStatus.Done(at(4)))

        cardRepository.getClosedCardsStream().first().single()
            .slots.first().status shouldBe SlotStatus.Unmarked
    }

    @Test
    fun `given a wish done on a card now closed, when its status is changed, then the change fails`() = runTest {
        givenAnOpenCard("c1", givenWishes(25))
        wishRepository.changeStatus(WishId("w0"), WishStatus.Done(at(3)))
        cardRepository.close(cardId("c1"), at(4))

        assertFailsWith<IllegalStateException> {
            wishRepository.changeStatus(WishId("w0"), WishStatus.Planned(at(5)))
        }
    }

    @Test
    fun `given a wish done after its card was closed, when it is taken back, then it is planned again`() = runTest {
        givenAnOpenCard("c1", givenWishes(25))
        cardRepository.close(cardId("c1"), at(3))
        wishRepository.changeStatus(WishId("w0"), WishStatus.Done(at(4)))

        wishRepository.changeStatus(WishId("w0"), WishStatus.Planned(at(5)))

        wishRepository.getWishesStream().first().first { it.id == WishId("w0") }
            .status shouldBe WishStatus.Planned(at(5))
    }

    @Test
    fun `given a closed card, when one of its wishes changes status later, then its slot keeps the status at the close`() = runTest {
        givenAnOpenCard("c1", givenWishes(25))
        wishRepository.changeStatus(WishId("w0"), WishStatus.Someday(at(3)))
        cardRepository.close(cardId("c1"), at(4))

        wishRepository.changeStatus(WishId("w0"), WishStatus.Planned(at(5)))

        cardRepository.getClosedCardsStream().first().single()
            .slots.first().wish.status shouldBe WishStatus.Someday(at(3))
    }

    @Test
    fun `given a closed card, when one of its wishes is renamed later, then its slot keeps the title at the close`() = runTest {
        givenAnOpenCard("c1", givenWishes(25))
        wishRepository.changeTitle(WishId("w0"), "renamed before", at(3))
        cardRepository.close(cardId("c1"), at(4))

        wishRepository.changeTitle(WishId("w0"), "renamed after", at(5))

        cardRepository.getClosedCardsStream().first().single()
            .slots.first().wish.title shouldBe "renamed before"
    }

    @Test
    fun `given the last slot is marked at the moment the card closes, then that wish is done on the card`() = runTest {
        givenAnOpenCard("c1", givenWishes(25))
        wishRepository.changeStatus(WishId("w0"), WishStatus.Done(at(3)))

        cardRepository.close(cardId("c1"), at(3))

        cardRepository.getClosedCardsStream().first().single()
            .slots.first().wish.status shouldBe WishStatus.Done(at(3))
    }

    @Test
    fun `given two changes at the same moment before the close, then the slot keeps the later one`() = runTest {
        givenAnOpenCard("c1", givenWishes(25))
        wishRepository.changeTitle(WishId("w0"), "first", at(3))
        wishRepository.changeTitle(WishId("w0"), "second", at(3))

        cardRepository.close(cardId("c1"), at(3))

        cardRepository.getClosedCardsStream().first().single()
            .slots.first().wish.title shouldBe "second"
    }

    @Test
    fun `given two status changes at the same moment before the close, then the slot keeps the later one`() = runTest {
        givenAnOpenCard("c1", givenWishes(25))
        wishRepository.changeStatus(WishId("w0"), WishStatus.Someday(at(3)))
        wishRepository.changeStatus(WishId("w0"), WishStatus.Planned(at(3)))

        cardRepository.close(cardId("c1"), at(3))

        cardRepository.getClosedCardsStream().first().single()
            .slots.first().wish.status shouldBe WishStatus.Planned(at(3))
    }

    @Test
    fun `given a wish closed on two cards, when it was renamed in between, then each card keeps its own title`() = runTest {
        val placed = givenWishes(25)
        givenAnOpenCard("c1", placed)
        cardRepository.close(cardId("c1"), at(3))
        wishRepository.changeTitle(WishId("w0"), "renamed", at(4))
        givenAnOpenCard("c2", placed)

        cardRepository.close(cardId("c2"), at(5))

        cardRepository.getClosedCardsStream().first()
            .map { it.slots.first().wish.title } shouldContainExactly listOf("renamed", "wish 0")
    }

    @Test
    fun `given the clock was set back before the close, then every slot shows its wish as it is now`() = runTest {
        givenAnOpenCard("c1", givenWishes(25))

        cardRepository.close(cardId("c1"), at(-100))

        cardRepository.getClosedCardsStream().first().single()
            .slots.map { it.wish.title } shouldContainExactly (0 until 25).map { "wish $it" }
    }

    @Test
    fun `given the closed cards are observed, when a label changes, then they emit again`() = runTest {
        givenAnOpenCard("c1", givenWishes(25))
        cardRepository.close(cardId("c1"), at(3))

        cardRepository.getClosedCardsStream().test {
            awaitItem().single().label shouldBe null

            cardRepository.changeLabel(cardId("c1"), "spring")

            awaitItem().single().label shouldBe "spring"
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `given a wish on an open card, when another card is created with it, then the create fails`() = runTest {
        val placed = givenWishes(26)
        givenAnOpenCard("c1", placed.take(25))

        assertFailsWith<IllegalStateException> {
            cardRepository.create(cardId("c2"), BingoCardLayout.of(placed.drop(1)), at(3))
        }
    }

    @Test
    fun `given a wish on an open card, when the create fails, then no card is added`() = runTest {
        val placed = givenWishes(26)
        givenAnOpenCard("c1", placed.take(25))

        runCatching {
            cardRepository.create(cardId("c2"), BingoCardLayout.of(placed.drop(1)), at(3))
        }

        cardRepository.getOpenCardsStream().first().map { it.id.value } shouldContainExactly listOf("c1")
    }

    @Test
    fun `given a deleted wish, when a card is created with it, then the create fails`() = runTest {
        val placed = givenWishes(25)
        givenAnOpenCard("c1", placed)
        cardRepository.close(cardId("c1"), at(3))
        wishRepository.delete(WishId("w0"), at(4))

        assertFailsWith<IllegalStateException> {
            cardRepository.create(cardId("c2"), BingoCardLayout.of(placed), at(5))
        }
    }

    @Test
    fun `given a wish renamed after its card closed, when it is deleted, then its slot is as it was at the close`() = runTest {
        givenAnOpenCard("c1", givenWishes(25))
        cardRepository.close(cardId("c1"), at(3))
        val closed = cardRepository.getClosedCardsStream().first()
        wishRepository.changeTitle(WishId("w0"), "renamed", at(4))

        wishRepository.delete(WishId("w0"), at(5))

        cardRepository.getClosedCardsStream().first() shouldBe closed
    }

    @Test
    fun `given the open cards are observed, when a wish is marked done, then they emit again`() = runTest {
        givenAnOpenCard("c1", givenWishes(25))

        cardRepository.getOpenCardsStream().test {
            awaitItem().single().slots.first().status shouldBe SlotStatus.Unmarked

            wishRepository.changeStatus(WishId("w0"), WishStatus.Done(at(3)))

            awaitItem().single().slots.first().status shouldBe SlotStatus.Marked(at(3))
            cancelAndIgnoreRemainingEvents()
        }
    }

    private suspend fun givenWishes(count: Int): List<Wish> =
        wishes(count).also { wishRepository.add(it) }

    private suspend fun givenAnOpenCard(id: String, placed: List<Wish>) {
        cardRepository.create(cardId(id), BingoCardLayout.of(placed), at(2))
    }
}
