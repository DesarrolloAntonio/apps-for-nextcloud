package com.desarrollodroide.nextcloudapps.data.database.dao

import android.content.Context
import androidx.room.Room
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.desarrollodroide.nextcloudapps.data.database.NewsDatabase
import com.desarrollodroide.nextcloudapps.data.database.entities.NewsFeedEntity
import com.desarrollodroide.nextcloudapps.data.database.entities.NewsFolderEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * `moveFeedsToRoot` contra una base de datos DE VERDAD.
 *
 * Hace falta Room real: la clave ajena de `news_feeds.folderId` sólo existe aquí, y es justo lo que
 * rompía (QA-A4-09). Con el DAO de mentira de `commonTest` el fallo no se ve.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(AndroidJUnit4::class)
class NewsFeedDaoInstrumentedTest {

    private lateinit var database: NewsDatabase
    private lateinit var feedDao: NewsFeedDao
    private lateinit var folderDao: NewsFolderDao

    private val cuenta = "alice@https://cloud.test.com"

    @Before
    fun setup() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        database = Room.inMemoryDatabaseBuilder<NewsDatabase>(context = context)
            .setDriver(BundledSQLiteDriver())
            .setQueryCoroutineContext(Dispatchers.IO)
            .build()
        feedDao = database.newsFeedDao()
        folderDao = database.newsFolderDao()
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun losFeedsDeUnaCarpetaBorradaSeQuedanEnLaRaiz() = runTest {
        // QA-A4-09: esto ponía `folderId = 0`, y no hay ninguna carpeta 0: SQLite rechazaba la
        // escritura («FOREIGN KEY constraint failed») DESPUÉS de que el servidor ya hubiera borrado
        // la carpeta, así que los feeds se quedaban apuntando a una carpeta inexistente y
        // desaparecían de la pantalla. Y aun pasando, la raíz se pinta con `folderId == null`.
        folderDao.upsertFolders(listOf(NewsFolderEntity(id = 7, name = "Tecnología", accountId = cuenta)))
        feedDao.upsertFeeds(listOf(feed(id = 1, folderId = 7), feed(id = 2, folderId = 7)))

        feedDao.moveFeedsToRoot(cuenta, folderId = 7)

        val feeds = feedDao.getFeeds(cuenta)
        assertEquals(2, feeds.size)
        feeds.forEach { assertNull("la raíz es NULL, no 0", it.folderId) }
    }

    @Test
    fun losFeedsDeOtraCarpetaNoSeTocan() = runTest {
        // La pareja negativa: sin esto, «se quedan en la raíz» pasaría igual con un código que
        // vaciara la carpeta de TODOS los feeds de la cuenta.
        folderDao.upsertFolders(
            listOf(
                NewsFolderEntity(id = 7, name = "Tecnología", accountId = cuenta),
                NewsFolderEntity(id = 8, name = "Android", accountId = cuenta)
            )
        )
        feedDao.upsertFeeds(listOf(feed(id = 1, folderId = 7), feed(id = 2, folderId = 8)))

        feedDao.moveFeedsToRoot(cuenta, folderId = 7)

        val feeds = feedDao.getFeeds(cuenta).associateBy { it.id }
        assertNull(feeds.getValue(1L).folderId)
        assertEquals(8L, feeds.getValue(2L).folderId)
    }

    private fun feed(id: Long, folderId: Long?) = NewsFeedEntity(
        id = id,
        url = "https://example.com/$id/rss",
        title = "Feed $id",
        faviconLink = null,
        added = 0,
        folderId = folderId,
        unreadCount = 0,
        ordering = 0,
        link = null,
        pinned = false,
        updateErrorCount = 0,
        lastUpdateError = null,
        accountId = cuenta
    )
}
