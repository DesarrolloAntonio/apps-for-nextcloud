package com.desarrollodroide.nextcloudapps.data.database

import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.SQLiteConnection
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.sqlite.execSQL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO

/**
 * Ver la nota de política en `DeckDatabaseFactory`.
 *
 * v1 → v2 (`DATA-31`): el `syncStatus` único de `news_items` se parte en `readSyncStatus` +
 * `starSyncStatus`. El motivo del cambio es justo lo que hace que la migración no pueda ser un
 * simple `ADD COLUMN`: **un artículo puede tener a la vez un cambio de leído y uno de favorito
 * pendientes**, y con un único campo el segundo pisaba al primero.
 *
 * Se recrea la tabla en vez de `ADD COLUMN` + `DROP COLUMN` por dos razones:
 * 1. Las dos columnas nuevas son `NOT NULL`. `ADD COLUMN NOT NULL` exige un `DEFAULT`, que queda
 *    grabado en el esquema, y entonces el `TableInfo` deja de casar con el que Room espera (que no
 *    tiene default) — la migración "funcionaría" y el arranque siguiente petaría por validación.
 * 2. El `CREATE TABLE` de abajo está copiado literal de `schemas/…NewsDatabase/2.json`, así que el
 *    resultado es idéntico al de una instalación limpia, columna por columna.
 *
 * `news_items` es la tabla HIJA de la FK (referencia a `news_feeds`), así que soltarla y recrearla
 * no arrastra a nadie por CASCADE.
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

        // El enum viejo (`NewsSyncStatus`) tenía los cinco valores en un solo eje. Cada pendiente se
        // reparte a su columna; lo que no era de ese eje queda SYNCED, que es lo que de verdad era.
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

        // Los índices se van con la tabla vieja; hay que recrearlos todos, no sólo los dos nuevos.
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
