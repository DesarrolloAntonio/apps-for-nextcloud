package com.desarrollodroide.nextcloudapps.domain.usecase.share

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray

/*
 * The contract with the iOS share extension (`iosApp/ShareExtension`).
 *
 * The extension does NOT link the Kotlin framework (extension memory limits and startup), does
 * not open Room and does not read the keychain: it only talks to the app through two JSON files in
 * the App Group container.
 *
 * 1. `share-destinations.json`: written by the app ([ExportShareDestinationsUseCase]): boards with
 *    their lists and cards, categories and notes, and Bookmarks folders, so the sheet shows the
 *    same destinations as the app, offline.
 * 2. `share-queue.json`: written by the extension, with what the user saved. The app moves it into
 *    Room when it returns to the foreground ([ImportSharedItemsUseCase]) and the usual offline
 *    queue uploads it.
 *
 * The field names are those of `ShareStore.swift`: if one is changed, change both.
 */

/** A Deck board where cards can be added, with its lists. */
data class ShareBoard(val id: Int, val title: String, val color: String?, val stacks: List<ShareStack>)

data class ShareStack(val id: Int, val title: String, val cards: List<ShareRef>)

/** A card or a note: just enough to pick it in the sheet. */
data class ShareRef(val id: Int, val title: String)

data class ShareNoteRef(val id: Int, val title: String, val category: String)

data class ShareFolder(val id: Int, val title: String, val depth: Int)

/** What the app leaves for the extension: the destinations of the signed-in account. */
data class ShareDestinations(
    /** Identifies the account: whatever is saved under another account is not imported. */
    val account: String,
    val boards: List<ShareBoard>,
    val categories: List<String>,
    val notes: List<ShareNoteRef>,
    val folders: List<ShareFolder>
)

fun ShareDestinations.toJson(): String = buildJsonObject {
    put("version", 1)
    put("account", account)
    putJsonArray("boards") {
        boards.forEach { board ->
            add(buildJsonObject {
                put("id", board.id)
                put("title", board.title)
                board.color?.let { put("color", it) }
                putJsonArray("stacks") {
                    board.stacks.forEach { stack ->
                        add(buildJsonObject {
                            put("id", stack.id)
                            put("title", stack.title)
                            put("cards", buildJsonArray {
                                stack.cards.forEach { card ->
                                    add(buildJsonObject { put("id", card.id); put("title", card.title) })
                                }
                            })
                        })
                    }
                }
            })
        }
    }
    putJsonArray("categories") { categories.forEach { add(kotlinx.serialization.json.JsonPrimitive(it)) } }
    putJsonArray("notes") {
        notes.forEach { note ->
            add(buildJsonObject {
                put("id", note.id)
                put("title", note.title)
                put("category", note.category)
            })
        }
    }
    putJsonArray("folders") {
        folders.forEach { folder ->
            add(buildJsonObject {
                put("id", folder.id)
                put("title", folder.title)
                put("depth", folder.depth)
            })
        }
    }
}.toString()

enum class ShareQueueTarget(val key: String) {
    DECK("deck"), NOTES("notes"), BOOKMARKS("bookmarks");

    companion object {
        fun of(key: String?): ShareQueueTarget? = entries.firstOrNull { it.key == key }
    }
}

/**
 * Something saved from the extension. Depending on [target] and [append], different fields are used:
 * - New Deck card: [boardId], [stackId], [title], [text] (description).
 * - Deck "Add to card": [boardId], [stackId], [cardId], [text].
 * - New note: [category], [title], [text]. "Add to note": [noteId], [text].
 * - Bookmarks: [url], [title], [folderId].
 */
data class ShareQueueItem(
    val id: String,
    val account: String,
    val target: ShareQueueTarget,
    val append: Boolean = false,
    val title: String = "",
    val text: String = "",
    val url: String? = null,
    val boardId: Int? = null,
    val stackId: Int? = null,
    val cardId: Int? = null,
    val category: String = "",
    val noteId: Int? = null,
    val folderId: Int? = null
)

private val lenientJson = Json { ignoreUnknownKeys = true; isLenient = true }

/**
 * The extension's queue. Whatever is not understood (a missing field, an unknown destination) is
 * skipped instead of dropping the whole queue: one broken item cannot leave the rest unimported.
 */
fun parseShareQueue(json: String): List<ShareQueueItem> {
    val root = runCatching { lenientJson.parseToJsonElement(json) }.getOrNull() ?: return emptyList()
    val items = when (root) {
        is JsonArray -> root
        is JsonObject -> root["items"]?.let { runCatching { it.jsonArray }.getOrNull() } ?: return emptyList()
        else -> return emptyList()
    }
    return items.mapNotNull { element ->
        runCatching {
            val o = element.jsonObject
            fun str(key: String) = o[key]?.jsonPrimitive?.contentOrNull
            fun int(key: String) = o[key]?.jsonPrimitive?.intOrNull
            ShareQueueItem(
                id = str("id") ?: return@runCatching null,
                account = str("account") ?: return@runCatching null,
                target = ShareQueueTarget.of(str("target")) ?: return@runCatching null,
                append = o["append"]?.jsonPrimitive?.booleanOrNull ?: false,
                title = str("title").orEmpty(),
                text = str("text").orEmpty(),
                url = str("url"),
                boardId = int("boardId"),
                stackId = int("stackId"),
                cardId = int("cardId"),
                category = str("category").orEmpty(),
                noteId = int("noteId"),
                folderId = int("folderId")
            )
        }.getOrNull()
    }
}

/** [existing] with [addition] at the end and a blank line in between (same as on Android). */
fun appendShared(existing: String?, addition: String): String {
    val base = existing.orEmpty().trimEnd()
    val extra = addition.trim()
    return when {
        extra.isEmpty() -> base
        base.isEmpty() -> extra
        else -> "$base\n\n$extra"
    }
}
