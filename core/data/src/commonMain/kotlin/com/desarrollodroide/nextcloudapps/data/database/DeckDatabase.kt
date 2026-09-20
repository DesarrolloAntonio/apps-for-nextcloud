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
    // 2: `CardEntity.referenceData` — el enlace que el servidor resuelve para las tarjetas cuyo
    // título es una URL. Ya tiene su migración de verdad: `DECK_MIGRATION_1_2` en
    // `DeckDatabaseFactory`, donde está también la política (cada bump, su `Migration`).
    // 4: `CardEntity.pendingFields` — qué campos se editaron sin red (QA17-07-01), para no pisar
    // al drenar lo que haya cambiado en el servidor. Migración: `DECK_MIGRATION_3_4`.
    version = 4,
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
