package com.rmakiyama.wishline.feature.archive

import com.rmakiyama.wishline.domain.BingoCard
import com.rmakiyama.wishline.domain.BingoCardId
import io.kotest.matchers.shouldBe
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant
import kotlin.test.Test
import kotlin.time.Instant

class PeriodTest {

    @Test
    fun `given a card closed in the year it started, then the end leaves the year out`() {
        noon(2026, 8, 11).toEndDateText(start = noon(2026, 5, 30)) shouldBe "8/11"
    }

    @Test
    fun `given a card closed in a later year, then the end carries its year`() {
        noon(2026, 2, 28).toEndDateText(start = noon(2025, 12, 20)) shouldBe "2026/2/28"
    }

    @Test
    fun `given a card, then the day it was made and the day it closed both count`() {
        card(createdAt = noon(2026, 5, 30), closedAt = noon(2026, 8, 11)).dayCount() shouldBe 74
    }

    @Test
    fun `given a card closed the day it was made, then it lasted one day`() {
        card(createdAt = noon(2026, 5, 30), closedAt = noon(2026, 5, 30)).dayCount() shouldBe 1
    }

    @Test
    fun `given the clock was set back before the close, then the card still lasted one day`() {
        card(createdAt = noon(2026, 5, 30), closedAt = noon(2026, 5, 1)).dayCount() shouldBe 1
    }

    private fun card(createdAt: Instant, closedAt: Instant): BingoCard = BingoCard(
        id = BingoCardId("c1"),
        number = 1,
        label = null,
        createdAt = createdAt,
        closedAt = closedAt,
        slots = emptyList(),
    )

    private fun noon(year: Int, month: Int, day: Int): Instant =
        LocalDateTime(year, month, day, 12, 0).toInstant(TimeZone.currentSystemDefault())
}
