package com.desarrollodroide.nextcloudapps.data.database

import androidx.room.ConstructedBy
import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.RoomDatabaseConstructor
import androidx.room.TypeConverters
import com.desarrollodroide.nextcloudapps.data.database.converters.DeckTypeConverters
import com.desarrollodroide.nextcloudapps.data.database.dao.AclRuleDao
import com.desarrollodroide.nextcloudapps.data.database.dao.AssignedUserDao
import com.desarrollodroide.nextcloudapps.data.database.dao.AttachmentDao
import com.desarrollodroide.nextcloudapps.data.database.dao.BoardDao
import com.desarrollodroide.nextcloudapps.data.database.dao.CardDao
import com.desarrollodroide.nextcloudapps.data.database.dao.CommentDao
import com.desarrollodroide.nextcloudapps.data.database.dao.LabelDao
import com.desarrollodroide.nextcloudapps.data.database.dao.PendingCloneOpDao
import com.desarrollodroide.nextcloudapps.data.database.dao.StackDao
import com.desarrollodroide.nextcloudapps.data.database.entities.AclRuleEntity
import com.desarrollodroide.nextcloudapps.data.database.entities.AssignedUserEntity
import com.desarrollodroide.nextcloudapps.data.database.entities.AttachmentEntity
import com.desarrollodroide.nextcloudapps.data.database.entities.BoardEntity
import com.desarrollodroide.nextcloudapps.data.database.entities.CardEntity
import com.desarrollodroide.nextcloudapps.data.database.entities.CardLabelCrossRef
import com.desarrollodroide.nextcloudapps.data.database.entities.CommentEntity
import com.desarrollodroide.nextcloudapps.data.database.entities.LabelEntity
import com.desarrollodroide.nextcloudapps.data.database.entities.PendingCloneOpEntity
import com.desarrollodroide.nextcloudapps.data.database.entities.StackEntity

@Database(
    entities = [
        BoardEntity::class,
        StackEntity::class,
        CardEntity::class,
        LabelEntity::class,
        CommentEntity::class,
        CardLabelCrossRef::class,
        AssignedUserEntity::class,
        AclRuleEntity::class,
        AttachmentEntity::class,
        PendingCloneOpEntity::class
    ],
    // 2: `CardEntity.referenceData` — the link the server resolves for cards whose title is a URL.
    // Migration: `DECK_MIGRATION_1_2` in `DeckDatabaseFactory`, which also holds the policy (every
    // version bump comes with its `Migration`).
    // 4: `CardEntity.pendingFields` — which fields were edited offline, so the drain does not overwrite
    // what changed on the server. Migration: `DECK_MIGRATION_3_4`.
    // 5: the same for boards and lists, and `CommentEntity.serverMessage`. Migration: `DECK_MIGRATION_4_5`.
    // 6: the key of `AttachmentEntity` is its number and its type. Migration: `DECK_MIGRATION_5_6`.
    version = 6,
    exportSchema = true
)
@ConstructedBy(DeckDatabaseConstructor::class)
@TypeConverters(DeckTypeConverters::class)
abstract class DeckDatabase : RoomDatabase() {
    abstract fun boardDao(): BoardDao
    abstract fun stackDao(): StackDao
    abstract fun cardDao(): CardDao
    abstract fun labelDao(): LabelDao
    abstract fun aclRuleDao(): AclRuleDao
    abstract fun assignedUserDao(): AssignedUserDao
    abstract fun attachmentDao(): AttachmentDao
    abstract fun commentDao(): CommentDao
    abstract fun pendingCloneOpDao(): PendingCloneOpDao
}

// The Room compiler generates the `actual` implementations.
@Suppress("KotlinNoActualForExpect")
expect object DeckDatabaseConstructor : RoomDatabaseConstructor<DeckDatabase> {
    override fun initialize(): DeckDatabase
}
