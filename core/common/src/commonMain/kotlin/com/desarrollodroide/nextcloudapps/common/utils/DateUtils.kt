package com.desarrollodroide.nextcloudapps.common.utils

import kotlinx.datetime.Instant
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import kotlin.time.ExperimentalTime

object DateUtils {

    /**
     * Format timestamp (epoch seconds) as full date with time.
     * Output: "12 Jan 2024 at 14:30"
     */
    @OptIn(ExperimentalTime::class)
    fun formatFullTimestamp(timestamp: Long): String {
        return try {
            val instant = Instant.fromEpochSeconds(timestamp)
            val localDateTime = instant.toLocalDateTime(TimeZone.currentSystemDefault())
            val monthName = localDateTime.month.name.take(3).lowercase().replaceFirstChar { it.uppercase() }
            val hour = localDateTime.hour.toString().padStart(2, '0')
            val minute = localDateTime.minute.toString().padStart(2, '0')
            "${localDateTime.dayOfMonth} $monthName ${localDateTime.year} at $hour:$minute"
        } catch (e: Exception) {
            ""
        }
    }
}
