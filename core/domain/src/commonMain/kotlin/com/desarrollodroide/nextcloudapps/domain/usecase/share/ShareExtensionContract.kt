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
 * El contrato con la extensión de compartir de iOS (`iosApp/ShareExtension`).
 *
 * La extensión NO enlaza el framework de Kotlin (memoria de las extensiones y arranque), ni abre
 * Room, ni lee el llavero: sólo habla con la app por dos ficheros JSON en el contenedor del App
 * Group.
 *
 * 1. `share-destinations.json` — lo escribe la app ([ExportShareDestinationsUseCase]): tableros con
 *    sus listas y tarjetas, categorías y notas, y carpetas de Bookmarks, para que la hoja enseñe
 *    los mismos destinos que la app sin red.
 * 2. `share-queue.json` — lo escribe la extensión: lo que el usuario ha guardado. La app lo pasa a
 *    Room al volver a primer plano ([ImportSharedItemsUseCase]) y la cola offline de siempre lo sube.
 *
 * Los nombres de los campos son los de `ShareStore.swift`: si se cambia uno, se cambian los dos.
 */

/** Un tablero de Deck donde se pueden añadir tarjetas, con sus listas. */
data class ShareBoard(val id: Int, val title: String, val color: String?, val stacks: List<ShareStack>)

data class ShareStack(val id: Int, val title: String, val cards: List<ShareRef>)

/** Una tarjeta o una nota: lo justo para elegirla en la hoja. */
data class ShareRef(val id: Int, val title: String)

data class ShareNoteRef(val id: Int, val title: String, val category: String)

data class ShareFolder(val id: Int, val title: String, val depth: Int)

/** Lo que la app deja a la extensión: los destinos de la cuenta con sesión abierta. */
data class ShareDestinations(
    /** Identifica la cuenta: lo que se guarde con otra cuenta no se importa. */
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
 * Una cosa guardada desde la extensión. Según [target] y [append] se usan unos campos u otros:
 * - Deck nueva: [boardId], [stackId], [title], [text] (descripción).
 * - Deck «Add to card»: [boardId], [stackId], [cardId], [text].
 * - Notes nueva: [category], [title], [text]. «Add to note»: [noteId], [text].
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
 * La cola de la extensión. Lo que no se entienda (un campo que falta, un destino desconocido) se
 * salta en vez de tirar la cola entera: un elemento roto no puede dejar los demás sin importar.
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

/** [existing] con [addition] al final y una línea en blanco entre medias (igual que en Android). */
fun appendShared(existing: String?, addition: String): String {
    val base = existing.orEmpty().trimEnd()
    val extra = addition.trim()
    return when {
        extra.isEmpty() -> base
        base.isEmpty() -> extra
        else -> "$base\n\n$extra"
    }
}
