package com.desarrollodroide.nextcloudapps.feature.news.ui.content

import kotlinx.datetime.Instant
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import kotlin.time.ExperimentalTime

/**
 * Epoch seconds as "12 Jan 2024 at 14:30", in the device's time zone.
 *
 * The date comes from the feed, so one that is out of range gives an empty text, not a crash.
 */
@OptIn(ExperimentalTime::class)
internal fun formatArticleDate(epochSeconds: Long): String {
    return try {
        val local = Instant.fromEpochSeconds(epochSeconds).toLocalDateTime(TimeZone.currentSystemDefault())
        val month = local.month.name.take(3).lowercase().replaceFirstChar { it.uppercase() }
        val hour = local.hour.toString().padStart(2, '0')
        val minute = local.minute.toString().padStart(2, '0')
        "${local.dayOfMonth} $month ${local.year} at $hour:$minute"
    } catch (_: Exception) {
        ""
    }
}
