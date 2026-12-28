package com.desarrollodroide.nextcloudapps.domain.sync

import com.desarrollodroide.nextcloudapps.model.NextcloudAccount
import com.desarrollodroide.nextcloudapps.model.text.UiText
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow

/** Owns no coroutine scope; the caller decides when to sync. */
interface TasksSyncManagerContract {

    /** Uploads what was changed here and brings what changed on the server. With nothing new it is a single request. */
    suspend fun sync(account: NextcloudAccount): Result<Unit>

    /**
     * Only uploads. With nothing to upload it asks for nothing.
     *
     * @return how many tasks the server has as they are here now. What it does not take is not a failure: it waits for
     * the user, and trying again would not change it.
     */
    suspend fun pushPending(account: NextcloudAccount): Result<Int>

    /**
     * Deletes from this device everything there is of the account. What was being brought meanwhile is not saved any
     * more.
     */
    suspend fun forget()

    /** What the user has to know about the upload, until [noticesShown]: it may happen with the screen closed. */
    val notices: StateFlow<List<UiText>>
    fun noticesShown(shown: List<UiText>)

    /** Everything written here that the server does not have, also what waits for an answer of the user. */
    fun observePendingSyncCount(account: NextcloudAccount): Flow<Int>

    /** Only what goes up by itself as soon as there is a connection. */
    fun observeUploadCount(account: NextcloudAccount): Flow<Int>
}
