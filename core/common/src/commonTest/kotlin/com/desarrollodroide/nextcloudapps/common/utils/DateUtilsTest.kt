package com.desarrollodroide.nextcloudapps.common.utils

import kotlinx.datetime.Instant
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.ExperimentalTime

/**
 * [DateUtils.formatServerDateTime] existe porque quien pintaba comentarios y actividad se limitaba a
 * **partir la cadena** por la `T` y quedarse con la hora, tirando el desfase. El servidor manda UTC,
 * así que un comentario escrito a las 07:48 en Madrid salía como 05:48 — dos horas en el pasado, y
 * justo debajo de un «Modified 07:47» que sí era local.
 *
 * Los tests no pueden fijar una hora concreta porque dependen del huso donde corran, así que
 * comprueban lo que sí es invariante: que el resultado es **el instante convertido a la zona del
 * sistema**, y no los caracteres de la cadena de entrada.
 */
@OptIn(ExperimentalTime::class)
class DateUtilsTest {

    @Test
    fun `convierte a la zona del dispositivo - no copia la hora de la cadena`() {
        val iso = "2026-09-03T05:48:58+00:00"

        val formateado = DateUtils.formatServerDateTime(iso)

        assertEquals(esperado(iso), formateado)
    }

    @Test
    fun `dos cadenas con el MISMO instante y distinto desfase dan lo mismo`() {
        // El mutante que mata: cortar la cadena da "05:48" para la primera y "07:48" para la
        // segunda, aunque son el mismo momento.
        val enUtc = "2026-09-03T05:48:58+00:00"
        val enMadrid = "2026-09-03T07:48:58+02:00"

        assertEquals(
            DateUtils.formatServerDateTime(enUtc),
            DateUtils.formatServerDateTime(enMadrid),
            "es el mismo instante: tiene que pintarse igual"
        )
    }

    @Test
    fun `la Z tambien se entiende`() {
        val iso = "2024-01-15T10:30:00Z"

        assertEquals(esperado(iso), DateUtils.formatServerDateTime(iso))
    }

    @Test
    fun `una cadena que no es una fecha se devuelve tal cual`() {
        // Lo que hacía antes ante un formato raro: no romper la pantalla.
        assertEquals("no soy una fecha", DateUtils.formatServerDateTime("no soy una fecha"))
    }

    /** El mismo cálculo, hecho a mano, para no fijar un huso concreto en el test. */
    private fun esperado(iso: String): String {
        val local = Instant.parse(iso).toLocalDateTime(TimeZone.currentSystemDefault())
        val mes = local.monthNumber.toString().padStart(2, '0')
        val dia = local.dayOfMonth.toString().padStart(2, '0')
        val hora = local.hour.toString().padStart(2, '0')
        val minuto = local.minute.toString().padStart(2, '0')
        return "${local.year}-$mes-$dia $hora:$minuto"
    }
}
