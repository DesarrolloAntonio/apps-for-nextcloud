package com.desarrollodroide.nextcloudapps.feature.deck.utils

/** What an entry of the activity tells, for its icon. */
enum class ActivityKind {
    COMMENT,
    ATTACHMENT,
    LABEL,
    CREATED,
    DELETED,
    ARCHIVED,
    RESTORED,
    MOVED,
    RENAMED,
    DESCRIPTION,
    DUE_DATE,
    DONE,
    ASSIGNED,

    /** Something else of the card, or the sentence does not let know what. */
    CHANGED,
    OTHER
}

/**
 * It comes from the image that the server gives to each entry: the [sentence] is in the language of the account.
 *
 * For the server all the changes of a card have the same image. Which one it was is only in the sentence, and only the
 * English one is understood: in another language they are all [ActivityKind.CHANGED].
 *
 * @param iconUrl such as `https://cloud.example.com/core/img/actions/comment.svg`.
 */
fun activityKindOf(iconUrl: String, sentence: String): ActivityKind {
    val image = iconUrl.substringAfterLast('/').substringBefore('.').removeSuffix("-dark").removeSuffix("-color")
    return when (image) {
        "comment" -> ActivityKind.COMMENT
        "files" -> ActivityKind.ATTACHMENT
        "tag" -> ActivityKind.LABEL
        "add" -> ActivityKind.CREATED
        "delete" -> ActivityKind.DELETED
        "archive" -> ActivityKind.ARCHIVED
        "history" -> ActivityKind.RESTORED
        "change" -> changeIn(sentence) ?: ActivityKind.CHANGED
        // Assigning somebody has the image of Deck itself, like whatever has none of its own.
        else -> changeIn(sentence) ?: ActivityKind.OTHER
    }
}

private fun changeIn(sentence: String): ActivityKind? {
    val words = sentence.lowercase()
    return when {
        // First, because it names the lists: many boards have one called "Done".
        "moved" in words -> ActivityKind.MOVED
        "due date" in words -> ActivityKind.DUE_DATE
        "description" in words -> ActivityKind.DESCRIPTION
        "done" in words -> ActivityKind.DONE
        "renamed" in words || "title" in words -> ActivityKind.RENAMED
        "assign" in words -> ActivityKind.ASSIGNED
        else -> null
    }
}
