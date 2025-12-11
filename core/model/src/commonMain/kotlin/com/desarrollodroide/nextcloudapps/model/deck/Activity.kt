package com.desarrollodroide.nextcloudapps.model.deck

import kotlinx.serialization.Serializable

/**
 * Domain model for Deck activity
 * Represents an activity event from the Nextcloud Activity API
 */
@Serializable
data class Activity(
    val activityId: Int,
    val app: String,
    val type: String,
    val user: String,
    val subject: String,
    val objectType: String, // "deck_board" or "deck_card"
    val objectId: Int,
    val objectName: String,
    val datetime: String, // ISO-8601 format
    val icon: String,
    val link: String
)

/**
 * Enum for Activity object types
 */
enum class ActivityObjectType(val value: String) {
    BOARD("deck_board"),
    CARD("deck_card");

    companion object {
        fun fromValue(value: String): ActivityObjectType? =
            entries.find { it.value == value }
    }
}
