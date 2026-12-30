package com.desarrollodroide.nextcloudapps.data.tripbook

import android.content.Context
import androidx.room.Room
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.desarrollodroide.nextcloudapps.data.database.TripbookDatabase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/** What the engine takes for granted of its store, with the real database. */
@RunWith(AndroidJUnit4::class)
class RoomTripbookStoreTest {

    private val database = Room.inMemoryDatabaseBuilder<TripbookDatabase>(ApplicationProvider.getApplicationContext<Context>())
        .setDriver(BundledSQLiteDriver()).setQueryCoroutineContext(Dispatchers.IO).build()
    private val store = RoomTripbookStore(database)

    @After
    fun tearDown() = database.close()

    private fun row(id: String, name: String?, parentId: String? = null, type: TripbookType = TripbookType.PLACE) =
        TripbookRow(
            type, id, parentId, version = 3,
            fields = JsonObject(mapOf("name" to (name?.let(::JsonPrimitive) ?: JsonNull))), serverFields = null
        )

    private fun entry(id: String) = OutboxEntry(type = TripbookType.PLACE, entityId = id, baseVersion = null, touchedAt = 5)

    @Test
    fun aRowComesBackAsItWas() = runBlocking {
        val row = row("a", null, parentId = "p").copy(
            serverFields = JsonObject(mapOf("name" to JsonPrimitive("“Ávila”"))), visibility = RowVisibility.ORPHAN
        )
        store.write("me") { putRow(row) }
        assertEquals(row, store.write("me") { row(TripbookType.PLACE, "a") })
        assertEquals(listOf(row), store.write("me") { children(TripbookType.PLACE, "p") })
    }

    @Test
    fun whatFailsHalfwayLeavesNothing() = runBlocking {
        runCatching {
            store.write("me") {
                putRow(row("a", "A"))
                putEntry(entry("a"))
                putState(SyncState("client"))
                error("the app is killed here")
            }
        }
        store.write("me") {
            assertNull(row(TripbookType.PLACE, "a"))
            assertTrue(entries().isEmpty())
            assertNull(state())
        }
    }

    @Test
    fun theOrderOfTheChangesIsNeverUsedAgain() = runBlocking {
        val first = store.write("me") {
            putEntry(entry("a"))
            entries().single().seq
        }
        val second = store.write("me") {
            removeEntry(first)
            putEntry(entry("b"))
            entries().single().seq
        }
        assertTrue("$second is not after $first", second > first)
        store.write("me") { putEntry(entries().single().copy(sendCount = 2)) }
        assertEquals(listOf(second to 2), store.write("me") { entries() }.map { it.seq to it.sendCount })
    }

    @Test
    fun anAccountDoesNotSeeTheOther() = runBlocking {
        store.write("me") {
            putRow(row("a", "Mine"))
            putEntry(entry("a"))
        }
        store.write("other") {
            putRow(row("a", "Theirs"))
            removeRow(TripbookType.PLACE, "b")
        }
        assertEquals(JsonPrimitive("Mine"), store.observeRows("me", TripbookType.PLACE).first().single().fields["name"])
        assertTrue(store.observeEntries("other").first().isEmpty())
    }

    @Test
    fun whatTheServerHasNeverConfirmedIsKnownUntilItDoes() = runBlocking {
        store.write("me") {
            putRow(row("a", "A").copy(version = 0))
            putRow(row("b", "B"))
        }
        store.write("other") { putRow(row("c", "C").copy(version = 0)) }
        val unconfirmed = store.observeUnconfirmed("me")
        assertEquals(setOf(TripbookType.PLACE to "a"), unconfirmed.first())
        store.write("me") { putRow(row("a", "A")) }
        withTimeout(5_000) { unconfirmed.first { it.isEmpty() } }
        Unit
    }

    @Test
    fun theScreensHearAboutEveryChange() = runBlocking {
        val rows = store.observeRows("me", TripbookType.PLACE)
        assertTrue(rows.first().isEmpty())
        store.write("me") { putRow(row("a", "A")) }
        withTimeout(5_000) { rows.first { it.size == 1 } }
        store.clear()
        withTimeout(5_000) { rows.first { it.isEmpty() } }
        assertNull(store.observeState("me").first())
    }
}
