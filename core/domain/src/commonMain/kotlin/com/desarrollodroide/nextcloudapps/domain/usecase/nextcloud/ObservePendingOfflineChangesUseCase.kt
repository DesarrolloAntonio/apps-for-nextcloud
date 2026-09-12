package com.desarrollodroide.nextcloudapps.domain.usecase.nextcloud

import com.desarrollodroide.nextcloudapps.data.sync.BookmarksSyncManagerContract
import com.desarrollodroide.nextcloudapps.data.sync.NewsSyncManagerContract
import com.desarrollodroide.nextcloudapps.data.sync.NotesSyncManagerContract
import com.desarrollodroide.nextcloudapps.data.sync.SyncManager
import com.desarrollodroide.nextcloudapps.model.NextcloudAccount
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine

/**
 * Cuántos cambios hechos sin red siguen sin llegar al servidor, sumando **los cuatro módulos**.
 *
 * Lo usa el aviso del logout (COMMON-7): cerrar sesión borra las bases locales y, con ellas, esa
 * cola. Antes la suma vivía en `SettingsViewModel` y **se había quedado sin News** (QA-A1-01,
 * 2026-09-11): con un artículo marcado leído sin red, el diálogo no avisaba y la marca se perdía.
 * Un módulo nuevo con cola offline tiene que entrar aquí.
 */
class ObservePendingOfflineChangesUseCase(
    private val deckSyncManager: SyncManager,
    private val notesSyncManager: NotesSyncManagerContract,
    private val bookmarksSyncManager: BookmarksSyncManagerContract,
    private val newsSyncManager: NewsSyncManagerContract
) {
    operator fun invoke(account: NextcloudAccount): Flow<Int> = combine(
        // La cola de Deck es global; las otras tres van por cuenta.
        deckSyncManager.observePendingSyncCount(),
        notesSyncManager.observePendingSyncCount(account),
        bookmarksSyncManager.observePendingSyncCount(account),
        newsSyncManager.observePendingSyncCount(account.id)
    ) { deck, notes, bookmarks, news -> deck + notes + bookmarks + news }
}
