package com.desarrollodroide.nextcloudapps.data.database

import androidx.room.migration.Migration
import androidx.sqlite.SQLiteConnection
import androidx.sqlite.execSQL
import kotlinx.coroutines.IO

/**
 * v1 → v2: adds the `referenceData` column to `cards` (reference cards: the raw title carries the
 * URL and the server resolves the real title).
 *
 * Nullable TEXT without `DEFAULT`: that is exactly what `ADD COLUMN` produces, so the resulting
 * schema matches what Room expects without recreating the table.
 */
val DECK_MIGRATION_1_2: Migration = object : Migration(1, 2) {
    override fun migrate(connection: SQLiteConnection) {
        connection.execSQL("ALTER TABLE `cards` ADD COLUMN `referenceData` TEXT")
    }
}

/**
 * v2 → v3: adds `syncStatus` to `card_label_cross_ref` (adding and removing labels offline).
 *
 * `NOT NULL DEFAULT 'SYNCED'` because everything already in the table came from the server. The
 * quoted literal is exactly what `@ColumnInfo(defaultValue = "SYNCED")` produces, so the migrated
 * schema matches what Room expects.
 */
val DECK_MIGRATION_2_3: Migration = object : Migration(2, 3) {
    override fun migrate(connection: SQLiteConnection) {
        connection.execSQL(
            "ALTER TABLE `card_label_cross_ref` ADD COLUMN `syncStatus` TEXT NOT NULL DEFAULT 'SYNCED'"
        )
    }
}

/**
 * 3 → 4: `cards.pendingFields`, the list of fields the user edited offline.
 * Nullable: rows already queued have no record of what was edited and are uploaded in full.
 */
val DECK_MIGRATION_3_4: Migration = object : Migration(3, 4) {
    override fun migrate(connection: SQLiteConnection) {
        connection.execSQL("ALTER TABLE `cards` ADD COLUMN `pendingFields` TEXT")
    }
}

/**
 * 4 → 5: `pendingFields` in `boards` and `stacks`, like the one of `cards`, and `comments.serverMessage`, the text that
 * an edit made offline replaces. All nullable: what was already queued has no record of either.
 *
 * Until now nobody wrote down that a card had been moved, nor told a copy that was edited from any other change. So
 * where a queued card is counts as chosen here, and an edited copy goes back to being one.
 */
val DECK_MIGRATION_4_5: Migration = object : Migration(4, 5) {
    override fun migrate(connection: SQLiteConnection) {
        connection.execSQL("ALTER TABLE `boards` ADD COLUMN `pendingFields` TEXT")
        connection.execSQL("ALTER TABLE `stacks` ADD COLUMN `pendingFields` TEXT")
        connection.execSQL("ALTER TABLE `comments` ADD COLUMN `serverMessage` TEXT")
        connection.execSQL(
            "UPDATE `cards` SET `syncStatus` = 'PENDING_CLONE' WHERE `syncStatus` = 'PENDING_UPDATE' " +
                "AND `id` IN (SELECT `tempCardId` FROM `pending_clone_ops`)"
        )
        connection.execSQL(
            "UPDATE `cards` SET `pendingFields` = `pendingFields` || ',order' " +
                "WHERE `syncStatus` = 'PENDING_UPDATE' AND `pendingFields` IS NOT NULL"
        )
    }
}

/**
 * 5 → 6: the key of `attachments` is `id` and `type`. With `id` alone, a file of Deck and one of Files with the same
 * number took the place of each other.
 *
 * SQLite cannot change a key, so the table is made again. Of a card that has lost one of its files the others are not
 * kept either: with none, they are all asked for again, and with some of them they would not be.
 */
val DECK_MIGRATION_5_6: Migration = object : Migration(5, 6) {
    override fun migrate(connection: SQLiteConnection) {
        val columns = "`id`, `cardId`, `type`, `data`, `lastModified`, `createdAt`, `createdBy`, `deletedAt`, " +
            "`extendedDataPath`, `extendedDataFileid`, `extendedDataData`, `extendedDataFilesize`, " +
            "`extendedDataMimetype`, `extendedDataHasPreview`, `extendedDataPermissions`"
        connection.execSQL(
            "CREATE TABLE IF NOT EXISTS `attachments_new` (`id` INTEGER NOT NULL, `cardId` INTEGER NOT NULL, " +
                "`type` TEXT NOT NULL, `data` TEXT NOT NULL, `lastModified` INTEGER NOT NULL, " +
                "`createdAt` INTEGER NOT NULL, `createdBy` TEXT NOT NULL, `deletedAt` INTEGER NOT NULL, " +
                "`extendedDataPath` TEXT, `extendedDataFileid` INTEGER, `extendedDataData` TEXT, " +
                "`extendedDataFilesize` INTEGER, `extendedDataMimetype` TEXT, `extendedDataHasPreview` INTEGER, " +
                "`extendedDataPermissions` INTEGER, PRIMARY KEY(`id`, `type`), " +
                "FOREIGN KEY(`cardId`) REFERENCES `cards`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )"
        )
        connection.execSQL(
            "INSERT INTO `attachments_new` ($columns) SELECT $columns FROM `attachments` WHERE " +
                "(SELECT COUNT(*) FROM `attachments` AS `here` WHERE `here`.`cardId` = `attachments`.`cardId`) >= " +
                "(SELECT `attachmentCount` FROM `cards` WHERE `cards`.`id` = `attachments`.`cardId`)"
        )
        connection.execSQL("DROP TABLE `attachments`")
        connection.execSQL("ALTER TABLE `attachments_new` RENAME TO `attachments`")
        connection.execSQL("CREATE INDEX IF NOT EXISTS `index_attachments_cardId` ON `attachments` (`cardId`)")
    }
}

fun openDeckDatabase(): DeckDatabase =
    databaseBuilder<DeckDatabase>("deck_database.db")
        .open(
            DECK_MIGRATION_1_2, DECK_MIGRATION_2_3, DECK_MIGRATION_3_4, DECK_MIGRATION_4_5, DECK_MIGRATION_5_6
        )
