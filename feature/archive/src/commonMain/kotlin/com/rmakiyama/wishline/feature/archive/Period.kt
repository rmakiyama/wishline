package com.rmakiyama.wishline.feature.archive

import androidx.compose.runtime.Composable
import com.rmakiyama.wishline.core.ui.text.toDateText
import com.rmakiyama.wishline.core.ui.text.toLocalDate
import com.rmakiyama.wishline.core.ui.text.toMonthDayText
import com.rmakiyama.wishline.domain.BingoCard
import org.jetbrains.compose.resources.stringResource
import kotlin.time.Instant

/** 2026/5/30 – 8/11 */
@Composable
internal fun BingoCard.periodText(): String {
    val closedAt = requireNotNull(closedAt) { "Only a closed card has a period" }
    return stringResource(Res.string.archive_period, createdAt.toDateText(), closedAt.toEndDateText(createdAt))
}

/** The year is only written when it is not the one the period started in. */
internal fun Instant.toEndDateText(start: Instant): String =
    if (toLocalDate().year == start.toLocalDate().year) toMonthDayText() else toDateText()
