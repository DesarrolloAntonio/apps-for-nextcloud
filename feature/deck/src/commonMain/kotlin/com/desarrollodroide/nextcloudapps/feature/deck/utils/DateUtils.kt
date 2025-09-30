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
            instant < now  // Solo es overdue si el momento exacto ya pasó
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
            isOverdue(dateString) -> 0  // Ya pasó el momento exacto
            isToday(dateString) && !isOverdue(dateString) -> 1  // Es hoy pero aún no ha pasado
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
            0 -> { // Overdue - Rojo
                Color(0xFFE53935).copy(alpha = 0.1f * alpha) to 
                Color(0xFFE53935).copy(alpha = alpha)
            }
            1 -> { // Today - Naranja
                Color(0xFFFF6F00).copy(alpha = 0.1f * alpha) to
                Color(0xFFFF6F00).copy(alpha = alpha)
            }
            2 -> { // Tomorrow - Amarillo
                Color(0xFFFFA000).copy(alpha = 0.1f * alpha) to
                Color(0xFFFFA000).copy(alpha = alpha)
            }
            else -> { // Future - Normal/Azul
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
                "hoy a las $hour:$minute"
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
}
