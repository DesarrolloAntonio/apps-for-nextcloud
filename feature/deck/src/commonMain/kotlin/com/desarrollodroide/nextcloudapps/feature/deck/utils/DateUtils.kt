package com.desarrollodroide.nextcloudapps.feature.deck.utils

import androidx.compose.ui.graphics.Color
import kotlinx.datetime.*
import kotlin.time.ExperimentalTime

object DateUtils {
    
    /**
     * Format due date based on proximity:
     * - Today: shows only time (14:30)
     * - Other days: shows date (25/12)
     */
    @OptIn(ExperimentalTime::class)
    fun formatDueDate(dateString: String?): String {
        if (dateString.isNullOrBlank()) return ""
        
        return try {
            val instant = Instant.parse(dateString)
            val localDateTime = instant.toLocalDateTime(TimeZone.currentSystemDefault())
            val today = kotlin.time.Clock.System.now().toLocalDateTime(TimeZone.currentSystemDefault()).date
            
            if (localDateTime.date == today) {
                // Today: show only time
                val hour = localDateTime.hour.toString().padStart(2, '0')
                val minute = localDateTime.minute.toString().padStart(2, '0')
                "$hour:$minute"
            } else {
                // Other days: show date
                val day = localDateTime.dayOfMonth.toString().padStart(2, '0')
                val month = localDateTime.monthNumber.toString().padStart(2, '0')
                "$day/$month"
            }
        } catch (e: Exception) {
            ""
        }
    }
    
    /**
     * Check if a date is overdue (past current time)
     * Returns true only if the exact time has passed
     */
    @OptIn(ExperimentalTime::class)
    fun isOverdue(dateString: String?): Boolean {
        if (dateString.isNullOrBlank()) return false
        
        return try {
            val instant = Instant.parse(dateString)
            val now = kotlin.time.Clock.System.now()
            instant < now  // Only overdue if the exact moment has already passed
        } catch (e: Exception) {
            false
        }
    }
    
    /**
     * Check if date is today
     */
    @OptIn(ExperimentalTime::class)
    fun isToday(dateString: String?): Boolean {
        if (dateString.isNullOrBlank()) return false
        
        return try {
            val instant = Instant.parse(dateString)
            val localDateTime = instant.toLocalDateTime(TimeZone.currentSystemDefault())
            val today = kotlin.time.Clock.System.now().toLocalDateTime(TimeZone.currentSystemDefault()).date
            localDateTime.date == today
        } catch (e: Exception) {
            false
        }
    }
    
    /**
     * Check if date is tomorrow
     */
    @OptIn(ExperimentalTime::class)
    fun isTomorrow(dateString: String?): Boolean {
        if (dateString.isNullOrBlank()) return false
        
        return try {
            val instant = Instant.parse(dateString)
            val localDateTime = instant.toLocalDateTime(TimeZone.currentSystemDefault())
            val tomorrow = kotlin.time.Clock.System.now()
                .plus(DatePeriod(days = 1), TimeZone.currentSystemDefault())
                .toLocalDateTime(TimeZone.currentSystemDefault()).date
            localDateTime.date == tomorrow
        } catch (e: Exception) {
            false
        }
    }
    
    /**
     * Get the proximity level for color coding:
     * 0 = overdue (red) - past the exact time
     * 1 = today (orange) - today but still future
     * 2 = tomorrow (yellow)
     * 3 = future (normal)
     */
    @OptIn(ExperimentalTime::class)
    fun getProximityLevel(dateString: String?): Int {
        if (dateString.isNullOrBlank()) return 3
        
        return when {
            isOverdue(dateString) -> 0  // Already past the due time
            isToday(dateString) && !isOverdue(dateString) -> 1  // Today but not yet due
            isTomorrow(dateString) -> 2
            else -> 3
        }
    }
    
    /**
     * Get colors based on proximity level
     * Returns a pair of (backgroundColor, textColor)
     */
    fun getProximityColors(proximityLevel: Int, alpha: Float = 1f): Pair<Color, Color> {
        return when (proximityLevel) {
            0 -> { // Overdue - Red
                Color(0xFFE53935).copy(alpha = 0.1f * alpha) to
                Color(0xFFE53935).copy(alpha = alpha)
            }
            1 -> { // Today - Orange
                Color(0xFFFF6F00).copy(alpha = 0.1f * alpha) to
                Color(0xFFFF6F00).copy(alpha = alpha)
            }
            2 -> { // Tomorrow - Yellow
                Color(0xFFFFA000).copy(alpha = 0.1f * alpha) to
                Color(0xFFFFA000).copy(alpha = alpha)
            }
            else -> { // Future - Normal/Blue
                Color(0xFF2196F3).copy(alpha = 0.1f * alpha) to
                Color(0xFF2196F3).copy(alpha = alpha)
            }
        }
    }
    
    /**
     * Get colors directly from date string
     * Convenience method that combines getProximityLevel and getProximityColors
     */
    @OptIn(ExperimentalTime::class)
    fun getDateColors(dateString: String?, alpha: Float = 1f): Pair<Color, Color> {
        val level = getProximityLevel(dateString)
        return getProximityColors(level, alpha)
    }
    
    /**
     * Format a date for display with time if it's today, otherwise just date
     */
    @OptIn(ExperimentalTime::class)
    fun formatDateTime(dateString: String?): String {
        if (dateString.isNullOrBlank()) return ""
        
        return try {
            val instant = Instant.parse(dateString)
            val localDateTime = instant.toLocalDateTime(TimeZone.currentSystemDefault())
            val today = kotlin.time.Clock.System.now().toLocalDateTime(TimeZone.currentSystemDefault()).date
            
            if (localDateTime.date == today) {
                val hour = localDateTime.hour.toString().padStart(2, '0')
                val minute = localDateTime.minute.toString().padStart(2, '0')
                "today at $hour:$minute"
            } else {
                val day = localDateTime.dayOfMonth.toString().padStart(2, '0')
                val month = localDateTime.monthNumber.toString().padStart(2, '0')
                val year = localDateTime.year
                "$day/$month/$year"
            }
        } catch (e: Exception) {
            dateString
        }
    }
    
    /**
     * Format timestamp (Long) as date/time for display
     * Used for lastModified, createdAt fields
     */
    @OptIn(ExperimentalTime::class)
    fun formatTimestamp(timestamp: Long): String {
        return try {
            val instant = Instant.fromEpochSeconds(timestamp)
            val localDateTime = instant.toLocalDateTime(TimeZone.currentSystemDefault())
            val today = kotlin.time.Clock.System.now().toLocalDateTime(TimeZone.currentSystemDefault()).date

            if (localDateTime.date == today) {
                val hour = localDateTime.hour.toString().padStart(2, '0')
                val minute = localDateTime.minute.toString().padStart(2, '0')
                "$hour:$minute"
            } else {
                val day = localDateTime.dayOfMonth.toString().padStart(2, '0')
                val month = localDateTime.monthNumber.toString().padStart(2, '0')
                "$day/$month"
            }
        } catch (e: Exception) {
            "Invalid date"
        }
    }

    /**
     * Categories for upcoming cards view
     */
    enum class UpcomingCategory {
        OVERDUE,
        TODAY,
        TOMORROW,
        NEXT_7_DAYS,
        LATER,
        NO_DUE_DATE
    }

    /**
     * Categorize a date string into upcoming category
     */
    @OptIn(ExperimentalTime::class)
    fun getUpcomingCategory(dateString: String?): UpcomingCategory {
        if (dateString.isNullOrBlank()) return UpcomingCategory.NO_DUE_DATE

        return try {
            val instant = Instant.parse(dateString)
            val localDate = instant.toLocalDateTime(TimeZone.currentSystemDefault()).date
            val now = kotlin.time.Clock.System.now()
            val today = now.toLocalDateTime(TimeZone.currentSystemDefault()).date

            // For overdue check, we compare the instant (includes time)
            if (instant < now && localDate < today) {
                return UpcomingCategory.OVERDUE
            }

            // Today but time might have passed
            if (localDate == today) {
                return if (instant < now) UpcomingCategory.OVERDUE else UpcomingCategory.TODAY
            }

            val tomorrow = today.plus(DatePeriod(days = 1))
            if (localDate == tomorrow) return UpcomingCategory.TOMORROW

            val next7Days = today.plus(DatePeriod(days = 7))
            if (localDate <= next7Days) return UpcomingCategory.NEXT_7_DAYS

            UpcomingCategory.LATER
        } catch (e: Exception) {
            UpcomingCategory.NO_DUE_DATE
        }
    }

    /**
     * Check if date is within the next 7 days (excluding today and tomorrow)
     */
    @OptIn(ExperimentalTime::class)
    fun isWithinNext7Days(dateString: String?): Boolean {
        if (dateString.isNullOrBlank()) return false

        return try {
            val instant = Instant.parse(dateString)
            val localDate = instant.toLocalDateTime(TimeZone.currentSystemDefault()).date
            val today = kotlin.time.Clock.System.now().toLocalDateTime(TimeZone.currentSystemDefault()).date
            val tomorrow = today.plus(DatePeriod(days = 1))
            val next7Days = today.plus(DatePeriod(days = 7))

            localDate > tomorrow && localDate <= next7Days
        } catch (e: Exception) {
            false
        }
    }

    /**
     * True if the due date falls within the next [days] days counting from today
     * (inclusive: today through today+days). Cards with no due date, or due
     * before today, return false. Used by the board due-date filter (WEEK/MONTH).
     */
    @OptIn(ExperimentalTime::class)
    fun isDueWithinDays(dateString: String?, days: Int): Boolean {
        if (dateString.isNullOrBlank()) return false

        return try {
            val instant = Instant.parse(dateString)
            val localDate = instant.toLocalDateTime(TimeZone.currentSystemDefault()).date
            val today = kotlin.time.Clock.System.now()
                .toLocalDateTime(TimeZone.currentSystemDefault()).date
            val limit = today.plus(DatePeriod(days = days))
            localDate >= today && localDate <= limit
        } catch (e: Exception) {
            false
        }
    }

    /**
     * Check if date is after 7 days from now
     */
    @OptIn(ExperimentalTime::class)
    fun isLater(dateString: String?): Boolean {
        if (dateString.isNullOrBlank()) return false

        return try {
            val instant = Instant.parse(dateString)
            val localDate = instant.toLocalDateTime(TimeZone.currentSystemDefault()).date
            val today = kotlin.time.Clock.System.now().toLocalDateTime(TimeZone.currentSystemDefault()).date
            val next7Days = today.plus(DatePeriod(days = 7))

            localDate > next7Days
        } catch (e: Exception) {
            false
        }
    }

    /**
     * Format relative time for upcoming cards (e.g., "in 4 days", "2 months ago")
     */
    @OptIn(ExperimentalTime::class)
    fun formatRelativeTime(dateString: String?): String {
        if (dateString.isNullOrBlank()) return ""

        return try {
            val instant = Instant.parse(dateString)
            val localDate = instant.toLocalDateTime(TimeZone.currentSystemDefault()).date
            val today = kotlin.time.Clock.System.now().toLocalDateTime(TimeZone.currentSystemDefault()).date

            val daysDiff = (localDate.toEpochDays() - today.toEpochDays()).toInt()

            when {
                daysDiff < -30 -> {
                    val months = (-daysDiff) / 30
                    if (months == 1) "1 month ago" else "$months months ago"
                }
                daysDiff < -1 -> "${-daysDiff} days ago"
                daysDiff == -1 -> "1 day ago"
                daysDiff == 0 -> {
                    val localDateTime = instant.toLocalDateTime(TimeZone.currentSystemDefault())
                    val hour = localDateTime.hour.toString().padStart(2, '0')
                    val minute = localDateTime.minute.toString().padStart(2, '0')
                    "at ${hour}:${minute}"
                }
                daysDiff == 1 -> "tomorrow"
                daysDiff <= 7 -> "in $daysDiff days"
                daysDiff <= 30 -> {
                    val weeks = daysDiff / 7
                    if (weeks == 1) "in 1 week" else "in $weeks weeks"
                }
                else -> {
                    val months = daysDiff / 30
                    if (months == 1) "in 1 month" else "in $months months"
                }
            }
        } catch (e: Exception) {
            ""
        }
    }
}
