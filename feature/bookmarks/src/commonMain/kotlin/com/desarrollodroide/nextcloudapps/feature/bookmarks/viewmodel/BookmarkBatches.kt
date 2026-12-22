package com.desarrollodroide.nextcloudapps.feature.bookmarks.viewmodel

import co.touchlab.kermit.Logger
import com.desarrollodroide.nextcloudapps.model.text.UiMessage
import com.desarrollodroide.nextcloudapps.model.text.UiText
import com.desarrollodroide.nextcloudapps.model.text.count
import com.desarrollodroide.nextcloudapps.model.text.text
import com.desarrollodroide.nextcloudapps.model.text.uiText

/** How a batch is told: [all] of them, or only [some]. */
internal interface BatchTexts {
    val name: String
    val all: UiMessage
    val some: UiMessage
}

internal enum class BookmarkBatch(override val all: UiMessage, override val some: UiMessage) : BatchTexts {
    DELETE(UiMessage.BOOKMARKS_DELETED, UiMessage.SOME_NOT_DELETED),
    MOVE(UiMessage.BOOKMARKS_MOVED, UiMessage.SOME_NOT_MOVED),
    TAG(UiMessage.BOOKMARKS_TAGGED, UiMessage.SOME_NOT_TAGGED)
}

internal enum class FolderBatch(override val all: UiMessage, override val some: UiMessage) : BatchTexts {
    DELETE(UiMessage.FOLDERS_DELETED, UiMessage.SOME_NOT_DELETED),
    MOVE(UiMessage.FOLDERS_MOVED, UiMessage.SOME_NOT_MOVED)
}

private val logger = Logger.withTag("BookmarkBatches")

/**
 * Runs [action] on each of [ids] and says how it went. It counts what FAILED, not only what went well: the server
 * can reject part of a batch, for example what belongs to another user in a shared folder.
 */
internal suspend fun runBatch(ids: Set<Int>, texts: BatchTexts, action: suspend (Int) -> Result<*>): UiText {
    val errors = ids.mapNotNull { id ->
        action(id).exceptionOrNull()?.also { logger.w(it) { "${texts.name} failed for $id" } }
    }
    if (errors.isEmpty()) return texts.all.count(ids.size)
    val outcome = texts.some.text(ids.size - errors.size, errors.size)
    return errors.last().uiText()?.let { UiMessage.WITH_REASON.text(outcome, it) } ?: outcome
}
