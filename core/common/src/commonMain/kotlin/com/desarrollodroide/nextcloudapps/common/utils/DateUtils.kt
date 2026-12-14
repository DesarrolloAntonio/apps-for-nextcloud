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
            val monthName = localDateTime.month.name.take(3).replaceFirstChar { it.uppercase() }
            val hour = localDateTime.hour.toString().padStart(2, '0')
            val minute = localDateTime.minute.toString().padStart(2, '0')
            "${localDateTime.dayOfMonth} $monthName ${localDateTime.year} at $hour:$minute"
        } catch (e: Exception) {
            ""
        }
    }

    /**
     * Formats a server ISO-8601 timestamp **in the device's time zone**.
     * Output: "2026-09-03 07:48".
     *
     * It exists because callers used to **split the string** at the `T` and keep the first five
     * characters of the time, throwing away the offset: a comment written at 07:48 in Madrid was
     * shown as 05:48, the UTC time the server sends. In winter the offset is one hour and in other
     * time zones it can be many.
     *
     * If the string cannot be parsed it is returned unchanged.
     */
    @OptIn(ExperimentalTime::class)
    fun formatServerDateTime(isoDateTime: String): String {
        return try {
            val local = Instant.parse(isoDateTime).toLocalDateTime(TimeZone.currentSystemDefault())
            val month = local.monthNumber.toString().padStart(2, '0')
            val day = local.dayOfMonth.toString().padStart(2, '0')
            val hour = local.hour.toString().padStart(2, '0')
            val minute = local.minute.toString().padStart(2, '0')
            "${local.year}-$month-$day $hour:$minute"
        } catch (_: Exception) {
            isoDateTime
        }
    }
}
