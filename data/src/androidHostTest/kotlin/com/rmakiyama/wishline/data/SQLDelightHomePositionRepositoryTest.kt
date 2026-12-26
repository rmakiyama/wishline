package com.rmakiyama.wishline.data

import com.rmakiyama.wishline.domain.HomePosition
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.shouldBe
import kotlinx.coroutines.test.runTest
import kotlin.test.Test

class SQLDelightHomePositionRepositoryTest {

    private val repository = SQLDelightHomePositionRepository(inMemoryDatabase())

    @Test
    fun `given nothing has been saved, then there is no last position`() = runTest {
        repository.getLast().shouldBeNull()
    }

    @Test
    fun `given a card was saved, then it is the last position`() = runTest {
        repository.save(HomePosition.Card(cardId("c1")))

        repository.getLast() shouldBe HomePosition.Card(cardId("c1"))
    }

    @Test
    fun `given the next card was saved, then it is the last position`() = runTest {
        repository.save(HomePosition.NextCard)

        repository.getLast() shouldBe HomePosition.NextCard
    }

    @Test
    fun `given a position was saved, when another is saved, then the later one is the last position`() = runTest {
        repository.save(HomePosition.Card(cardId("c1")))

        repository.save(HomePosition.Card(cardId("c2")))

        repository.getLast() shouldBe HomePosition.Card(cardId("c2"))
    }
}
