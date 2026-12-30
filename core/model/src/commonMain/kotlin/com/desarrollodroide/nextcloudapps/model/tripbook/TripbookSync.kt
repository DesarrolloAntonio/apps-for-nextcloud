package com.desarrollodroide.nextcloudapps.model.tripbook

/** Whether the server can be used from this app. */
enum class TripbookAvailability {
    AVAILABLE,
    NOT_INSTALLED,

    /** Tripbook is there, but it is too old for the app. */
    SERVER_TOO_OLD,

    /** The app is too old for the Tripbook of the server. */
    APP_TOO_OLD
}

/** The kind of thing a change is about. */
enum class TripbookThing { PLACE, COLLECTION, CATEGORY, PHOTO, TRIP, STOP }

enum class AttentionKind {
    /** The same text was changed here and on the server. */
    CONFLICT,

    /** It was deleted elsewhere while it was being changed here. */
    DELETED_ELSEWHERE,

    /** The server does not take what was written. */
    REFUSED,

    /** The server does not answer to this change. */
    STUCK
}

/** A change that needs the user. [ref] is what the answer has to say. */
data class TripbookAttention(
    val ref: Long,
    val kind: AttentionKind,
    val thing: TripbookThing,
    val thingId: String,
    /** The name of the place, trip or stop. Blank if it has none. */
    val name: String,
    val fields: List<AttentionField> = emptyList(),
    /** Two texts can be kept one after the other; two names cannot. */
    val canKeepBoth: Boolean = false,
)

/** What was written here and what the server has. [day] is the one of a note of a day. */
data class AttentionField(
    val field: String,
    val mine: String,
    val server: String,
    val day: String? = null,
)

enum class AttentionAnswer { MINE, SERVER, BOTH, CREATE_AGAIN, RETRY, DISCARD }
