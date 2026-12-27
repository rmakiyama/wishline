package com.rmakiyama.wishline.data

import app.cash.sqldelight.db.SqlDriver
import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import com.rmakiyama.wishline.data.db.WishlineDatabase
import com.rmakiyama.wishline.domain.BingoCardId
import com.rmakiyama.wishline.domain.Wish
import com.rmakiyama.wishline.domain.WishId
import com.rmakiyama.wishline.domain.WishStatus
import java.util.Properties
import kotlin.time.Instant

internal fun inMemoryDatabase(): WishlineDatabase =
    WishlineDatabase(newDriver().also { WishlineDatabase.Schema.create(it) })

/** An empty database, without any table yet. */
internal fun newDriver(): SqlDriver {
    val properties = Properties().apply { setProperty("foreign_keys", "true") }
    return JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY, properties)
}

internal fun at(day: Int): Instant = Instant.fromEpochMilliseconds(day * 86_400_000L)

internal fun cardId(value: String): BingoCardId = BingoCardId(value)

internal fun wish(id: String, title: String, at: Instant = at(1)): Wish = Wish(
    id = WishId(id),
    title = title,
    status = WishStatus.Planned(at),
    createdAt = at,
)

internal fun wishes(count: Int, at: Instant = at(1)): List<Wish> =
    (0 until count).map { wish("w$it", "wish $it", at) }
