package com.desarrollodroide.nextcloudapps.network.model.response.deck

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement

/**
 * Activity DTO from Nextcloud Activity API (OCS)
 * Endpoint: /ocs/v2.php/apps/activity/api/v2/activity/filter
 *
 * Note: subject_rich and message_rich fields are arrays with mixed types:
 * - First element is a String template
 * - Second element is an Object with parameters
 * We use JsonElement to handle this dynamic structure.
 */
@Serializable
data class ActivityDTO(
    @SerialName("activity_id")
    val activityId: Int,
    val app: String,
    val type: String,
    val user: String,
    val subject: String,
    @SerialName("subject_rich")
    val subjectRich: List<JsonElement> = emptyList(),
    @SerialName("message")
    val message: String = "",
    @SerialName("message_rich")
    val messageRich: List<JsonElement> = emptyList(),
    @SerialName("object_type")
    val objectType: String,
    @SerialName("object_id")
    val objectId: Int,
    @SerialName("object_name")
    val objectName: String = "",
    val datetime: String, // ISO-8601 format
    val icon: String = "",
    val link: String = "",
    val objects: Map<String, String> = emptyMap()
)

/**
 * OCS Activity Response wrapper
 * The Activity API returns data in standard OCS format
 */
@Serializable
data class ActivityOcsResponseDTO(
    val ocs: ActivityOcsWrapperDTO
)

@Serializable
data class ActivityOcsWrapperDTO(
    val meta: OcsMetaDTO,
    val data: List<ActivityDTO>
)
