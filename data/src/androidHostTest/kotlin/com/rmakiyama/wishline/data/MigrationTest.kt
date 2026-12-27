package com.rmakiyama.wishline.data

import app.cash.sqldelight.db.QueryResult
import app.cash.sqldelight.db.SqlDriver
import com.rmakiyama.wishline.data.db.WishlineDatabase
import com.rmakiyama.wishline.domain.WishId
import com.rmakiyama.wishline.domain.WishStatus
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.shouldBe
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlin.test.Test

/** Starts from the schema an installed app already has, so [VERSION_1] never follows the `.sq` files. */
class MigrationTest {

    @Test
    fun `given a version 1 database, when it is migrated, then its schema is that of a new one`() {
        val migrated = version1Driver().also(::migrate)
        val created = newDriver().also { WishlineDatabase.Schema.create(it) }

        migrated.schema() shouldContainExactly created.schema()
    }

    @Test
    fun `given a card closed on version 1, when it is migrated, then the card still lists its wishes`() = runTest {
        val driver = version1Driver()
        driver.insertAClosedCard()
        migrate(driver)

        val card = SQLDelightBingoCardRepository(WishlineDatabase(driver)).getClosedCardsStream().first().single()

        card.closedAt shouldBe at(3)
        card.slots.map { it.wish.title } shouldContainExactly (0..24).map { "wish $it" }
        card.slots.first().wish.status shouldBe WishStatus.Done(at(2))
    }

    @Test
    fun `given wishes from version 1, when they are migrated, then all are listed`() = runTest {
        val driver = version1Driver()
        driver.insertAClosedCard()
        migrate(driver)

        val wishes = SQLDelightWishRepository(WishlineDatabase(driver)).getWishesStream().first()

        wishes.map { it.id.value }.toSet() shouldBe (0..24).map { "w$it" }.toSet()
    }

    @Test
    fun `given a wish back from a card closed on version 1, when it is deleted, then the next card no longer offers it`() = runTest {
        val driver = version1Driver()
        driver.insertAClosedCard()
        migrate(driver)
        val repository = SQLDelightWishRepository(WishlineDatabase(driver))

        repository.delete(WishId("w1"), at(4))

        repository.getUnassignedWishesStream().first().map { it.id.value } shouldContainExactly
            (2..24).map { "w$it" }
    }

    private fun version1Driver(): SqlDriver = newDriver().also { driver ->
        VERSION_1.split(";").filter(String::isNotBlank).forEach(driver::run)
    }

    private fun migrate(driver: SqlDriver) {
        WishlineDatabase.Schema.migrate(driver, oldVersion = 1, newVersion = WishlineDatabase.Schema.version)
    }

    /** The first of the 25 wishes is done; the rest went back unmarked. */
    private fun SqlDriver.insertAClosedCard() {
        val created = at(1).toEpochMilliseconds()
        val done = at(2).toEpochMilliseconds()
        run("INSERT INTO bingo_card VALUES ('c1', 1, NULL, $created, ${at(3).toEpochMilliseconds()})")
        repeat(25) { i ->
            val (status, statusAt, markedAt) =
                if (i == 0) Triple("DONE", done, "$done") else Triple("PLANNED", created, "NULL")
            run("INSERT INTO wish VALUES ('w$i', 'wish $i', '$status', $statusAt, $created)")
            run("INSERT INTO bingo_slot VALUES ('c1', $i, 'w$i', $markedAt)")
            run("INSERT INTO wish_title_change VALUES ('t$i', 'w$i', 'wish $i', $created)")
            run("INSERT INTO wish_status_change VALUES ('s$i', 'w$i', 'PLANNED', NULL, $created)")
        }
        run("INSERT INTO wish_status_change VALUES ('done', 'w0', 'DONE', 'c1', $done)")
    }
}

private fun SqlDriver.run(sql: String) {
    execute(identifier = null, sql = sql, parameters = 0)
}

/** Every column, index and foreign key, one line each. The stored SQL text differs after an ALTER TABLE. */
private fun SqlDriver.schema(): List<String> = executeQuery(
    identifier = null,
    sql = """
        SELECT t.name || ' column ' || c.cid || ' ' || c.name || ' ' || c.type || ' ' || c."notnull" || ' '
            || coalesce(c.dflt_value, '-') || ' ' || c.pk
        FROM sqlite_master AS t JOIN pragma_table_info(t.name) AS c WHERE t.type = 'table'
        UNION ALL
        SELECT t.name || ' index ' || i.name || ' ' || i."unique" || ' ' || i.partial || ' ' || c.seqno || ' ' || c.name
        FROM sqlite_master AS t JOIN pragma_index_list(t.name) AS i JOIN pragma_index_info(i.name) AS c
        WHERE t.type = 'table'
        UNION ALL
        SELECT t.name || ' foreign key ' || f."from" || ' ' || f."table" || ' ' || f."to" || ' ' || f.on_delete
        FROM sqlite_master AS t JOIN pragma_foreign_key_list(t.name) AS f WHERE t.type = 'table'
        ORDER BY 1
    """.trimIndent(),
    mapper = { cursor ->
        val lines = buildList {
            while (cursor.next().value) add(checkNotNull(cursor.getString(0)))
        }
        QueryResult.Value(lines)
    },
    parameters = 0,
).value

private const val VERSION_1 = """
    CREATE TABLE wish (
        id TEXT NOT NULL PRIMARY KEY,
        title TEXT NOT NULL,
        status TEXT NOT NULL,
        status_at INTEGER NOT NULL,
        created_at INTEGER NOT NULL
    );

    CREATE TABLE bingo_card (
        id TEXT NOT NULL PRIMARY KEY,
        number INTEGER NOT NULL UNIQUE,
        label TEXT,
        created_at INTEGER NOT NULL,
        closed_at INTEGER
    );

    CREATE TABLE bingo_slot (
        bingo_card_id TEXT NOT NULL REFERENCES bingo_card(id) ON DELETE RESTRICT,
        position INTEGER NOT NULL,
        wish_id TEXT NOT NULL REFERENCES wish(id) ON DELETE RESTRICT,
        marked_at INTEGER,
        PRIMARY KEY (bingo_card_id, position)
    );

    CREATE INDEX bingo_slot_wish ON bingo_slot(wish_id);

    CREATE TABLE wish_status_change (
        id TEXT NOT NULL PRIMARY KEY,
        wish_id TEXT NOT NULL REFERENCES wish(id) ON DELETE RESTRICT,
        status TEXT NOT NULL,
        bingo_card_id TEXT REFERENCES bingo_card(id) ON DELETE RESTRICT,
        changed_at INTEGER NOT NULL
    );

    CREATE INDEX wish_status_change_wish ON wish_status_change(wish_id);

    CREATE TABLE wish_title_change (
        id TEXT NOT NULL PRIMARY KEY,
        wish_id TEXT NOT NULL REFERENCES wish(id) ON DELETE RESTRICT,
        title TEXT NOT NULL,
        changed_at INTEGER NOT NULL
    );

    CREATE INDEX wish_title_change_wish ON wish_title_change(wish_id);

    CREATE TABLE app_preference (
        pref_key TEXT NOT NULL PRIMARY KEY,
        pref_value TEXT NOT NULL
    );
"""
