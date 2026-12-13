package com.desarrollodroide.nextcloudapps.domain.usecase.nextcloud

import com.desarrollodroide.nextcloudapps.domain.sync.BookmarksSyncManagerContract
import com.desarrollodroide.nextcloudapps.domain.sync.NewsSyncManagerContract
import com.desarrollodroide.nextcloudapps.domain.sync.NotesSyncManagerContract
import com.desarrollodroide.nextcloudapps.domain.sync.SyncManager
import com.desarrollodroide.nextcloudapps.model.NextcloudAccount
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOf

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
    /**
     * @param includeNews `false` para el disparador de la subida automática con la app abierta.
     * News llena su cola **sólo con leer**: cada artículo que pasa al hacer scroll queda pendiente.
     * Si eso programa la subida, la lista se sincroniza sin parar mientras lees (2026-10-21). News
     * sube lo suyo al cambiar de feed o carpeta y al pasar la app a segundo plano.
     */
    operator fun invoke(account: NextcloudAccount, includeNews: Boolean = true): Flow<Int> = combine(
        // La cola de Deck es global; las otras tres van por cuenta.
        deckSyncManager.observePendingSyncCount(),
        notesSyncManager.observePendingSyncCount(account),
        bookmarksSyncManager.observePendingSyncCount(account),
        if (includeNews) newsSyncManager.observePendingSyncCount(account.id) else flowOf(0)
    ) { deck, notes, bookmarks, news -> deck + notes + bookmarks + news }
}
