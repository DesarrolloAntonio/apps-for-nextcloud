package com.desarrollodroide.nextcloudapps.model.deck

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class Card(
    val id: Int,
    val title: String, // Maximum 255 characters in API v1.1
    val description: String? = null,
    val stackId: Int,
    val type: String = "plain",
    val lastModified: Long, // Changed from Int to Long
    val createdAt: Long, // Changed from Int to Long
    val labels: List<Label>? = null,
    val assignedUsers: List<AssignedUser>? = null,
    val attachments: List<Attachment>? = null,
    val attachmentCount: Int? = null,
    val owner: String,
    val order: Int = 999,
    val archived: Boolean = false,
    val done: String? = null,
    val duedate: String? = null, // ISO-8601 format or null
    val color: String? = null, // hex without '#'; server 1.18.0+ (null on older servers)
    val startdate: String? = null, // ISO-8601 format or null (server 1.18.0+)
    val deletedAt: Int = 0,
    val commentsUnread: Int = 0,
    val commentsCount: Int = 0,
    val overdue: Int = 0,
    @SerialName("ETag")
    val etag: String? = null,
    /**
     * Lo que el servidor sabe del enlace que lleva la tarjeta, tal cual lo manda (JSON en crudo).
     *
     * Deck resuelve por su cuenta las tarjetas cuyo título es una URL y devuelve aquí un
     * `{"richObjectType":"open-graph","richObject":{…}}` con el título de verdad de la página, su
     * descripción y su miniatura. **Es lo que hace que en la web se vea «GitHub - …/OmniRoute» y no
     * la URL pelada**: la web no guarda un título transformado, lo resuelve al pintar.
     *
     * Llegaba bien por la red desde siempre (`CardDTO.referenceData`, con su serializador a medida
     * porque el objeto reventaba el parseo) pero el mapper lo tiraba, así que ninguna pantalla
     * podía usarlo. Para leerlo, [cardReferenceOf].
     */
    val referenceData: String? = null
)

@Serializable
data class AssignedUser(
    val id: Int,
    val participant: Owner,
    val cardId: Int
)

@Serializable
data class CreateCardRequest(
    val title: String,
    val type: String = "plain",
    val order: Int = 999,
    val description: String? = null,
    val duedate: String? = null // ISO-8601 format
)

/**
 * A partial update of a card. Every field defaults to [Patch.Unchanged]; `CardRepositoryImpl`
 * fills the unchanged ones from the **cached card** before calling the API, because Deck's card
 * `PUT` is a full replace and resets anything we omit (see [Patch] / `CARD-PUT-001`).
 *
 * `type` and `owner` are deliberately not modelled: the repository always supplies the card's
 * current type and the session's username.
 */
data class UpdateCardRequest(
    val title: Patch<String> = Patch.Unchanged,
    val description: Patch<String?> = Patch.Unchanged,
    val duedate: Patch<String?> = Patch.Unchanged, // ISO-8601; Set(null) clears it
    val startdate: Patch<String?> = Patch.Unchanged, // ISO-8601; Set(null) clears it
    val done: Patch<String?> = Patch.Unchanged,    // ISO-8601; Set(null) un-marks it
    val color: Patch<String?> = Patch.Unchanged,   // hex without '#'
    val order: Patch<Int> = Patch.Unchanged,
    /** Guarded server-side, so it is only sent when explicitly patched. */
    val archived: Patch<Boolean> = Patch.Unchanged
)

@Serializable
data class ReorderCardRequest(
    val order: Int,
    val stackId: Int
)

@Serializable
data class AssignLabelRequest(
    val labelId: Int
)

@Serializable
data class AssignUserRequest(
    val userId: String
)
