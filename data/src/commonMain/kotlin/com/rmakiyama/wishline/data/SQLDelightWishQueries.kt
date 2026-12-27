package com.rmakiyama.wishline.data

import app.cash.sqldelight.coroutines.asFlow
import app.cash.sqldelight.coroutines.mapToList
import com.rmakiyama.wishline.data.db.WishlineDatabase
import com.rmakiyama.wishline.domain.BingoCardId
import com.rmakiyama.wishline.domain.PooledWish
import com.rmakiyama.wishline.domain.WishId
import com.rmakiyama.wishline.domain.WishQueries
import dev.zacsweers.metro.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext

@Inject
class SQLDelightWishQueries(
    database: WishlineDatabase,
) : WishQueries {

    private val wishQueries = database.wishQueries
    private val slotQueries = database.bingoSlotQueries

    override fun getPooledWishesStream(): Flow<List<PooledWish>> {
        return wishQueries
            .selectPooled { id, title, status, statusAt, createdAt, openCardNumber, isMarkedOnClosedCard ->
                PooledWish(
                    wish = toWish(id, title, status, statusAt, createdAt),
                    openCardNumber = openCardNumber?.toInt(),
                    isMarkedOnClosedCard = isMarkedOnClosedCard,
                )
            }
            .asFlow()
            .mapToList(Dispatchers.IO)
    }

    override suspend fun fullyMarkedOpenCardId(id: WishId): BingoCardId? {
        return withContext(Dispatchers.IO) {
            slotQueries.selectFullyMarkedOpenCardIdForWish(id.value)
                .executeAsOneOrNull()
                ?.let(::BingoCardId)
        }
    }
}
