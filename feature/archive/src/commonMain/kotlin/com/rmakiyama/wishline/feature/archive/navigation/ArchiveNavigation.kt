package com.rmakiyama.wishline.feature.archive.navigation

import androidx.navigation3.runtime.EntryProviderScope
import androidx.navigation3.runtime.NavKey
import com.rmakiyama.wishline.domain.BingoCardId
import com.rmakiyama.wishline.feature.archive.ArchiveDetailScreen
import com.rmakiyama.wishline.feature.archive.ArchiveScreen
import com.rmakiyama.wishline.navigation.ArchiveDetailRoute
import com.rmakiyama.wishline.navigation.ArchiveRoute

fun EntryProviderScope<NavKey>.archiveEntry(onCardClick: (BingoCardId) -> Unit) {
    entry<ArchiveRoute> {
        ArchiveScreen(onCardClick = onCardClick)
    }
}

fun EntryProviderScope<NavKey>.archiveDetailEntry(onBack: () -> Unit) {
    entry<ArchiveDetailRoute> { route ->
        ArchiveDetailScreen(cardId = BingoCardId(route.cardId), onBack = onBack)
    }
}
