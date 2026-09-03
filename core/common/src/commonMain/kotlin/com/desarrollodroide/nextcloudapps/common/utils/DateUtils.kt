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
     * Formatea una marca ISO-8601 del servidor **en la zona horaria del dispositivo**.
     * Salida: "2026-09-03 07:48".
     *
     * Existe porque quien la necesitaba se limitaba a **partir la cadena** por la `T` y quedarse con
     * los cinco primeros caracteres de la hora, tirando el desfase: un comentario escrito a las
     * 07:48 en Madrid se pintaba como 05:48, la hora UTC que manda el servidor (medido en el
     * emulador el 2026-09-03). En invierno el desfase es de una hora y en otros husos, de muchas.
     *
     * Si la cadena no se puede interpretar se devuelve tal cual, que es lo que hacía antes.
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
