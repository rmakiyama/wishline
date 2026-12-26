package com.rmakiyama.wishline.data

import com.rmakiyama.wishline.data.db.WishlineDatabase
import com.rmakiyama.wishline.domain.BingoCardId
import com.rmakiyama.wishline.domain.HomePosition
import com.rmakiyama.wishline.domain.HomePositionRepository
import dev.zacsweers.metro.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.withContext

@Inject
class SQLDelightHomePositionRepository(
    private val database: WishlineDatabase,
) : HomePositionRepository {

    private val queries = database.appPreferenceQueries

    override suspend fun getLast(): HomePosition? {
        return withContext(Dispatchers.IO) {
            queries.selectByKey(KEY_HOME_POSITION).executeAsOneOrNull()?.toHomePosition()
        }
    }

    override suspend fun save(position: HomePosition) {
        withContext(Dispatchers.IO) {
            queries.upsert(pref_key = KEY_HOME_POSITION, pref_value = position.toValue())
        }
    }

    private fun HomePosition.toValue(): String = when (this) {
        is HomePosition.Card -> id.value
        HomePosition.NextCard -> VALUE_NEXT_CARD
    }

    private fun String.toHomePosition(): HomePosition =
        if (this == VALUE_NEXT_CARD) HomePosition.NextCard else HomePosition.Card(BingoCardId(this))

    private companion object {
        const val KEY_HOME_POSITION = "home_position"

        /** Shares the column with card ids, which are UUIDs and so never read like this. */
        const val VALUE_NEXT_CARD = "next_card"
    }
}
