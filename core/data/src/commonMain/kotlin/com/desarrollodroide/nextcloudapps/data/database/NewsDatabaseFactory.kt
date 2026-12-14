package com.desarrollodroide.nextcloudapps.data.database

import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.SQLiteConnection
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.sqlite.execSQL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO

/**
 * See the policy note in `DeckDatabaseFactory`.
 *
 * v1 → v2: the single `syncStatus` of `news_items` is split into `readSyncStatus` +
 * `starSyncStatus`. The reason for the change is also why the migration cannot be a plain
 * `ADD COLUMN`: **an article can have a pending read change and a pending starred change at the
 * same time**, and with a single field the second one overwrote the first.
 *
 * The table is recreated instead of `ADD COLUMN` + `DROP COLUMN` for two reasons:
 * 1. The two new columns are `NOT NULL`. `ADD COLUMN NOT NULL` requires a `DEFAULT`, which gets
 *    recorded in the schema, and then the `TableInfo` no longer matches what Room expects (which
 *    has no default): the migration would "work" and the next launch would fail validation.
 * 2. The `CREATE TABLE` below is copied verbatim from `schemas/…NewsDatabase/2.json`, so the
 *    result is identical to a clean install, column by column.
 *
 * `news_items` is the CHILD table of the FK (it references `news_feeds`), so dropping and
 * recreating it does not take anything else with it through CASCADE.
 */
val NEWS_MIGRATION_1_2: Migration = object : Migration(1, 2) {
    override fun migrate(connection: SQLiteConnection) {
        connection.execSQL(
            "CREATE TABLE IF NOT EXISTS `news_items_new` (" +
                "`id` INTEGER NOT NULL, `guid` TEXT NOT NULL, `guidHash` TEXT NOT NULL, " +
                "`url` TEXT, `title` TEXT, `author` TEXT, `pubDate` INTEGER, `body` TEXT, " +
                "`enclosureMime` TEXT, `enclosureLink` TEXT, `mediaThumbnail` TEXT, " +
                "`mediaDescription` TEXT, `feedId` INTEGER NOT NULL, `unread` INTEGER NOT NULL, " +
                "`starred` INTEGER NOT NULL, `lastModified` INTEGER, `fingerprint` TEXT, " +
                "`rtl` INTEGER NOT NULL, `accountId` TEXT NOT NULL, `cachedAt` INTEGER NOT NULL, " +
                "`readSyncStatus` TEXT NOT NULL, `starSyncStatus` TEXT NOT NULL, " +
                "PRIMARY KEY(`id`), " +
                "FOREIGN KEY(`feedId`) REFERENCES `news_feeds`(`id`) " +
                "ON UPDATE NO ACTION ON DELETE CASCADE )"
        )

        // The old enum (`NewsSyncStatus`) had all five values on a single axis. Each pending value goes to
        // its own column; anything that did not belong to that axis becomes SYNCED, which is what it was.
        connection.execSQL(
            "INSERT INTO `news_items_new` (" +
                "`id`, `guid`, `guidHash`, `url`, `title`, `author`, `pubDate`, `body`, " +
                "`enclosureMime`, `enclosureLink`, `mediaThumbnail`, `mediaDescription`, " +
                "`feedId`, `unread`, `starred`, `lastModified`, `fingerprint`, `rtl`, " +
                "`accountId`, `cachedAt`, `readSyncStatus`, `starSyncStatus`) " +
                "SELECT `id`, `guid`, `guidHash`, `url`, `title`, `author`, `pubDate`, `body`, " +
                "`enclosureMime`, `enclosureLink`, `mediaThumbnail`, `mediaDescription`, " +
                "`feedId`, `unread`, `starred`, `lastModified`, `fingerprint`, `rtl`, " +
                "`accountId`, `cachedAt`, " +
                "CASE WHEN `syncStatus` IN ('PENDING_READ', 'PENDING_UNREAD') " +
                "THEN `syncStatus` ELSE 'SYNCED' END, " +
                "CASE WHEN `syncStatus` IN ('PENDING_STAR', 'PENDING_UNSTAR') " +
                "THEN `syncStatus` ELSE 'SYNCED' END " +
                "FROM `news_items`"
        )

        connection.execSQL("DROP TABLE `news_items`")
        connection.execSQL("ALTER TABLE `news_items_new` RENAME TO `news_items`")

        // The indexes go away with the old table; all of them have to be recreated, not just the two new ones.
        connection.execSQL("CREATE INDEX IF NOT EXISTS `index_news_items_feedId` ON `news_items` (`feedId`)")
        connection.execSQL("CREATE INDEX IF NOT EXISTS `index_news_items_unread` ON `news_items` (`unread`)")
        connection.execSQL("CREATE INDEX IF NOT EXISTS `index_news_items_starred` ON `news_items` (`starred`)")
        connection.execSQL("CREATE INDEX IF NOT EXISTS `index_news_items_lastModified` ON `news_items` (`lastModified`)")
        connection.execSQL("CREATE INDEX IF NOT EXISTS `index_news_items_accountId` ON `news_items` (`accountId`)")
        connection.execSQL("CREATE INDEX IF NOT EXISTS `index_news_items_readSyncStatus` ON `news_items` (`readSyncStatus`)")
        connection.execSQL("CREATE INDEX IF NOT EXISTS `index_news_items_starSyncStatus` ON `news_items` (`starSyncStatus`)")
    }
}

fun getNewsRoomDatabase(
    builder: RoomDatabase.Builder<NewsDatabase>
): NewsDatabase {
    return builder
        .setDriver(BundledSQLiteDriver())
        .setQueryCoroutineContext(Dispatchers.IO)
        .addMigrations(NEWS_MIGRATION_1_2)
        .fallbackToDestructiveMigrationOnDowngrade(dropAllTables = true)
        .build()
}

expect fun getNewsDatabaseBuilder(): RoomDatabase.Builder<NewsDatabase>
