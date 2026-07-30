package com.desarrollodroide.nextcloudapps.data.database

import androidx.room.ConstructedBy
import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.RoomDatabaseConstructor
import androidx.room.TypeConverters
import com.desarrollodroide.nextcloudapps.data.database.converters.NewsTypeConverters
import com.desarrollodroide.nextcloudapps.data.database.dao.NewsFeedDao
import com.desarrollodroide.nextcloudapps.data.database.dao.NewsFolderDao
import com.desarrollodroide.nextcloudapps.data.database.dao.NewsItemDao
import com.desarrollodroide.nextcloudapps.data.database.entities.NewsFeedEntity
import com.desarrollodroide.nextcloudapps.data.database.entities.NewsFolderEntity
import com.desarrollodroide.nextcloudapps.data.database.entities.NewsItemEntity

@Database(
    entities = [
        NewsFolderEntity::class,
        NewsFeedEntity::class,
        NewsItemEntity::class
    ],
    version = 2,
    exportSchema = true
)
@ConstructedBy(NewsDatabaseConstructor::class)
@TypeConverters(NewsTypeConverters::class)
abstract class NewsDatabase : RoomDatabase() {
    abstract fun newsFolderDao(): NewsFolderDao
    abstract fun newsFeedDao(): NewsFeedDao
    abstract fun newsItemDao(): NewsItemDao
}

// The Room compiler generates the `actual` implementations.
@Suppress("KotlinNoActualForExpect")
expect object NewsDatabaseConstructor : RoomDatabaseConstructor<NewsDatabase> {
    override fun initialize(): NewsDatabase
}
