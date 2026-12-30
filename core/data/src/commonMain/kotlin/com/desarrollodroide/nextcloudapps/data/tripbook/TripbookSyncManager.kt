package com.desarrollodroide.nextcloudapps.data.tripbook

import co.touchlab.kermit.Logger
import com.desarrollodroide.nextcloudapps.data.database.dao.TripbookDao
import com.desarrollodroide.nextcloudapps.data.database.entities.TripbookPhotoUploadEntity
import com.desarrollodroide.nextcloudapps.data.sync.key
import com.desarrollodroide.nextcloudapps.domain.sync.TripbookSyncManagerContract
import com.desarrollodroide.nextcloudapps.model.NextcloudAccount
import com.desarrollodroide.nextcloudapps.model.tripbook.AttentionAnswer
import com.desarrollodroide.nextcloudapps.model.tripbook.AttentionField
import com.desarrollodroide.nextcloudapps.model.tripbook.AttentionKind
import com.desarrollodroide.nextcloudapps.model.tripbook.TripbookAttention
import com.desarrollodroide.nextcloudapps.model.tripbook.TripbookAvailability
import com.desarrollodroide.nextcloudapps.model.tripbook.TripbookThing
import com.desarrollodroide.nextcloudapps.network.api.tripbook.TripbookApi
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonPrimitive

internal class TripbookSyncManager(
    private val api: TripbookApi,
    private val store: TripbookStore,
    private val dao: TripbookDao,
    private val photos: PlacePhotoUploader,
    private val engine: TripbookSyncEngine = TripbookSyncEngine(api, store),
    private val answers: TripbookAnswers = TripbookAnswers(store, photos::move),
) : TripbookSyncManagerContract {

    private val logger = Logger.withTag("TripbookSyncManager")

    /** The accounts whose server is known to have Tripbook: it is asked once each time the app starts. */
    private val available = mutableSetOf<String>()

    override suspend fun sync(account: NextcloudAccount): Result<TripbookAvailability> {
        val availability = try {
            if (account.key in available) TripbookAvailability.AVAILABLE else availabilityOf(account)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            logger.w(e) { "Could not ask the server for Tripbook" }
            return Result.failure(e)
        }
        if (availability != TripbookAvailability.AVAILABLE) return Result.success(availability)
        return withPhotos(account) { syncChanges(account) }.map { availability }.onFailure {
            // It may have been taken away since.
            available -= account.key
        }
    }

    override suspend fun pushChanges(account: NextcloudAccount): Result<Int> = engine.push(account.key)

    override suspend fun syncChanges(account: NextcloudAccount): Result<Int> = engine.sync(account.key)

    /** The images go after the changes, and what the server says of them comes with another download. */
    private suspend fun withPhotos(account: NextcloudAccount, changes: suspend () -> Result<Int>): Result<Int> {
        val epoch = store.epoch
        val taken = changes()
        // The session has been closed meanwhile: another download would bring back the data that has just been deleted.
        if (taken.isFailure || store.epoch != epoch) return taken
        return try {
            val round = photos.upload(account.key)
            if (round.hasNews && store.epoch == epoch) syncChanges(account).onSuccess { photos.clean(account.key) }
            round.failure?.let { Result.failure(it) } ?: Result.success(taken.getOrThrow() + round.uploaded)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private suspend fun availabilityOf(account: NextcloudAccount): TripbookAvailability {
        val capabilities = api.capabilities() ?: return TripbookAvailability.NOT_INSTALLED
        return when {
            capabilities.syncProtocol > SYNC_PROTOCOL -> TripbookAvailability.APP_TOO_OLD
            capabilities.syncProtocol < SYNC_PROTOCOL || !capabilities.trips -> TripbookAvailability.SERVER_TOO_OLD
            else -> TripbookAvailability.AVAILABLE.also { available += account.key }
        }
    }

    override suspend fun pushPending(account: NextcloudAccount): Result<Int> {
        if (observeUploadCount(account).first() == 0) return Result.success(0)
        return withPhotos(account) { pushChanges(account) }
    }

    override fun observeUploadCount(account: NextcloudAccount): Flow<Int> = combine(
        store.observeEntries(account.key),
        store.observeUnconfirmed(account.key),
        store.observeRows(account.key, TripbookType.PHOTO),
        dao.observeUploads(account.key)
    ) { entries, unconfirmed, photos, uploads ->
        val changes = uploadable(entries, unconfirmed)
        // A photo that is new is one thing that waits, and not two.
        val counted = changes.map { it.entityId }.toSet()
        val ready = photos.filter { it.canTakeImage }.map { it.id }.toSet() - counted
        changes.size + uploads.count { it.canGo && it.photoId in ready }
    }.distinctUntilChanged().flowOn(Dispatchers.Default)

    override fun observePendingSyncCount(account: NextcloudAccount): Flow<Int> =
        combine(store.observeEntries(account.key), dao.observeUploads(account.key)) { entries, uploads ->
            val ids = entries.map { it.entityId }.toSet()
            entries.size + uploads.count { it.photoId !in ids && it.failures != PlacePhotoUploader.TAKEN }
        }.distinctUntilChanged()

    // ==================== What needs the user ====================

    override fun observeAttention(account: NextcloudAccount): Flow<List<TripbookAttention>> {
        val rows = combine(THINGS.keys.map { store.observeRows(account.key, it) }) { all ->
            all.toList().flatten().associateBy { it.type to it.id }
        }
        return combine(store.observeEntries(account.key), rows, dao.observeUploads(account.key)) { entries, all, uploads ->
            attentionOf(entries, all) + uploads.mapNotNull { imageProblem(it, all) }
        }
            .distinctUntilChanged().flowOn(Dispatchers.Default)
    }

    private fun attentionOf(
        entries: List<OutboxEntry>,
        rows: Map<Pair<TripbookType, String>, TripbookRow>
    ): List<TripbookAttention> {
        val waiting = entries.filter { it.state.needsUser }
        val seen = mutableSetOf<Pair<TripbookType, String>>()
        return waiting.mapNotNull { entry ->
            val row = rows[entry.type to entry.entityId]
            // What was inside something that is gone goes with it.
            val top = row?.let { topOrphan(it, rows) }
            if (top != null) {
                if (!seen.add(top.type to top.id)) return@mapNotNull null
                return@mapNotNull item(entry, top, AttentionKind.DELETED_ELSEWHERE)
            }
            // A collection's place and the like: nothing the user would recognise.
            if (entry.type !in THINGS) return@mapNotNull null
            // It points to something that is gone, and that is what is asked about.
            val pointsToAsked = entry.type.referencesIn(entry.fields).values
                .any { rows[it]?.visibility == RowVisibility.ORPHAN }
            if (pointsToAsked) return@mapNotNull null
            val kind = when (entry.state) {
                EntryState.CONFLICT -> AttentionKind.CONFLICT
                EntryState.QUARANTINED -> AttentionKind.STUCK
                else -> AttentionKind.REFUSED
            }
            item(entry, row, kind)
        }
    }

    /** An image that the server does not take. Its [TripbookAttention.ref] is below zero: it is not an entry. */
    private fun imageProblem(
        upload: TripbookPhotoUploadEntity,
        rows: Map<Pair<TripbookType, String>, TripbookRow>
    ): TripbookAttention? {
        if (upload.failures < PlacePhotoUploader.MAX_FAILURES) return null
        val placeId = rows[TripbookType.PHOTO to upload.photoId]?.parentId ?: return null
        return TripbookAttention(
            ref = -1L - (upload.photoId.hashCode().toLong() and 0x7FFFFFFF),
            kind = if (upload.failures >= PlacePhotoUploader.REFUSED) AttentionKind.REFUSED else AttentionKind.STUCK,
            thing = TripbookThing.PHOTO,
            thingId = upload.photoId,
            name = rows[TripbookType.PLACE to placeId]?.fields?.string("name").orEmpty()
        )
    }

    private fun topOrphan(
        row: TripbookRow,
        rows: Map<Pair<TripbookType, String>, TripbookRow>
    ): TripbookRow? {
        if (row.visibility != RowVisibility.ORPHAN) return null
        val parentType = row.type.parentField?.let { row.type.referenceOf(it) } ?: return row
        return row.parentId?.let { rows[parentType to it] }?.takeIf { it.visibility == RowVisibility.ORPHAN } ?: row
    }

    private fun item(entry: OutboxEntry, row: TripbookRow?, kind: AttentionKind): TripbookAttention {
        val server = row?.serverFields ?: EMPTY
        val unreadable = UNREADABLE_FIELDS + entry.type.referencesIn(entry.fields).keys
        val said = if (kind == AttentionKind.DELETED_ELSEWHERE) emptyMap() else entry.fields - unreadable
        val fields = said.map { (key, mine) ->
            AttentionField(
                field = if (key.startsWith(DAY_NOTE_PREFIX)) DAY_NOTES else key,
                mine = mine.readable(),
                server = server.valueOf(key).readable(),
                day = key.takeIf { it.startsWith(DAY_NOTE_PREFIX) }?.removePrefix(DAY_NOTE_PREFIX)
            )
        }
        return TripbookAttention(
            ref = entry.seq,
            kind = kind,
            thing = THINGS[row?.type ?: entry.type] ?: TripbookThing.PLACE,
            thingId = row?.id ?: entry.entityId,
            name = (row?.fields ?: entry.fields).string("name").orEmpty(),
            fields = fields,
            canKeepBoth = kind == AttentionKind.CONFLICT &&
                entry.fields.keys.all { it in LONG_TEXT_FIELDS || it.startsWith(DAY_NOTE_PREFIX) }
        )
    }

    private fun JsonElement?.readable(): String = when (this) {
        null, JsonNull -> ""
        is JsonPrimitive -> content
        is JsonArray -> joinToString(", ") { it.readable() }
        else -> toString()
    }

    override suspend fun answer(
        account: NextcloudAccount,
        attention: TripbookAttention,
        answer: AttentionAnswer
    ): String? {
        val key = account.key
        if (attention.ref < 0) {
            if (answer == AttentionAnswer.RETRY) photos.retry(key, attention.thingId) else discardPhoto(key, attention.thingId)
            return null
        }
        when (answer) {
            AttentionAnswer.MINE -> answers.keepMine(key, attention.ref)
            AttentionAnswer.BOTH -> answers.keepBoth(key, attention.ref)
            AttentionAnswer.RETRY -> answers.retry(key, attention.ref)
            AttentionAnswer.SERVER, AttentionAnswer.DISCARD ->
                if (attention.kind == AttentionKind.DELETED_ELSEWHERE) {
                    answers.forget(key, attention.type(), attention.thingId)
                } else {
                    answers.discard(key, attention.ref)
                }
            AttentionAnswer.CREATE_AGAIN -> return answers.createAgain(key, attention.type(), attention.thingId)
        }
        return null
    }

    private suspend fun discardPhoto(accountId: String, photoId: String) {
        TripbookEdits(store).change(accountId) { delete(TripbookType.PHOTO, photoId) }
        photos.clean(accountId)
    }

    private fun TripbookAttention.type(): TripbookType = THINGS.entries.first { it.value == thing }.key

    private companion object {
        const val SYNC_PROTOCOL = 1
        val THINGS = mapOf(
            TripbookType.PLACE to TripbookThing.PLACE,
            TripbookType.COLLECTION to TripbookThing.COLLECTION,
            TripbookType.CATEGORY to TripbookThing.CATEGORY,
            TripbookType.PHOTO to TripbookThing.PHOTO,
            TripbookType.TRIP to TripbookThing.TRIP,
            TripbookType.STOP to TripbookThing.STOP
        )
    }
}
