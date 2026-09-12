package com.desarrollodroide.nextcloudapps.data.database.dao

import android.content.Context
import androidx.room.Room
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.desarrollodroide.nextcloudapps.data.database.NewsDatabase
import com.desarrollodroide.nextcloudapps.data.database.entities.NewsItemEntity
import com.desarrollodroide.nextcloudapps.model.news.NewsReadSyncStatus
import com.desarrollodroide.nextcloudapps.model.news.NewsStarSyncStatus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * El recorte del cuerpo en las listas de toda la cuenta (QA-A13-04).
 *
 * Hace falta Room de verdad: lo que se prueba es el `substr` de la consulta, que el DAO de mentira
 * no tiene.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(AndroidJUnit4::class)
class NewsItemDaoInstrumentedTest {

    private lateinit var database: NewsDatabase
    private lateinit var itemDao: NewsItemDao

    private val cuenta = "alice@https://cloud.test.com"
    private val cuerpoLargo = "x".repeat(20_000)

    @Before
    fun setup() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        database = Room.inMemoryDatabaseBuilder<NewsDatabase>(context = context)
            .setDriver(BundledSQLiteDriver())
            .setQueryCoroutineContext(Dispatchers.IO)
            .build()
        itemDao = database.newsItemDao()
        // La tabla tiene clave ajena contra `news_feeds`: sin el feed, el insert revienta.
        kotlinx.coroutines.runBlocking {
            database.newsFeedDao().upsertFeeds(
                listOf(
                    com.desarrollodroide.nextcloudapps.data.database.entities.NewsFeedEntity(
                        id = 1,
                        url = "https://example.com/rss",
                        title = "Feed",
                        faviconLink = null,
                        added = 0,
                        folderId = null,
                        unreadCount = 0,
                        ordering = 0,
                        link = null,
                        pinned = false,
                        updateErrorCount = 0,
                        lastUpdateError = null,
                        accountId = cuenta
                    )
                )
            )
        }
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun lasListasDeTodaLaCuentaTraenElCuerpoRecortado() = runTest {
        // Con la cuenta real son ~9.500 artículos: 11,5 MB de cuerpos para pintar vistas previas de
        // 100 caracteres. Medido en el emulador sobre la base de datos de verdad: 11.500.796 bytes
        // enteros frente a 1.042.132 recortados.
        itemDao.upsertItems(listOf(item(id = 1, unread = true, starred = true)))

        val todos = itemDao.observeAllItems(cuenta).first()
        val sinLeer = itemDao.observeUnreadItems(cuenta).first()
        val favoritos = itemDao.observeStarredItems(cuenta).first()

        listOf(todos, sinLeer, favoritos).forEach { lista ->
            assertEquals(1, lista.size)
            assertEquals(500, lista.first().body!!.length)
        }
    }

    @Test
    fun elArticuloPedidoPorIdConserva_TODO_elCuerpo() = runTest {
        // La pareja negativa: el detalle lee por id y ahí no se puede recortar nada, o el artículo
        // saldría cortado a media frase.
        itemDao.upsertItems(listOf(item(id = 1, unread = true, starred = false)))

        val entero = itemDao.getItemById(1, cuenta)

        assertTrue(entero != null)
        assertEquals(cuerpoLargo.length, entero!!.body!!.length)
    }

    private fun item(id: Long, unread: Boolean, starred: Boolean) = NewsItemEntity(
        id = id,
        guid = "guid-$id",
        guidHash = "hash-$id",
        url = "https://example.com/$id",
        title = "Artículo $id",
        author = "Alguien",
        pubDate = 1_000L,
        body = cuerpoLargo,
        enclosureMime = null,
        enclosureLink = null,
        mediaThumbnail = null,
        mediaDescription = null,
        feedId = 1,
        unread = unread,
        starred = starred,
        lastModified = 1_000L,
        fingerprint = "fp-$id",
        rtl = false,
        accountId = cuenta,
        readSyncStatus = NewsReadSyncStatus.SYNCED,
        starSyncStatus = NewsStarSyncStatus.SYNCED
    )
}
