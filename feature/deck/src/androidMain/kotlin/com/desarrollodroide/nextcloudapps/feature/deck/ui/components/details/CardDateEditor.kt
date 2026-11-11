package com.desarrollodroide.nextcloudapps.feature.deck.ui.components.details

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.desarrollodroide.nextcloudapps.feature.deck.utils.DateColors
import com.desarrollodroide.nextcloudapps.feature.deck.utils.DateUtils
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atStartOfDayIn
import kotlinx.datetime.toInstant
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Instant

/**
 * El valor de una fecha en el panel de atributos: la fecha en negrita y, al lado, cuánto queda
 * —«in 9 days»— en una pastilla teñida por proximidad (vencida → rojo, hoy → naranja…).
 *
 * Es sólo el VALOR: ni cabecera ni botón de quitar. La fila del panel pone el icono y el nombre,
 * y de editar se encarga [CardDateTimePickerDialog], que también permite borrarla.
 */
@Composable
fun CardDateValue(
    value: String,
    modifier: Modifier = Modifier,
) {
    val (backgroundColor, textColor) = DateColors.getDateColors(value)
    val relative = DateUtils.formatRelativeTime(value)

    // FlowRow y la pastilla sin cortes: con la letra al 150 % no cabían las dos en una línea y la
    // pastilla partía la palabra («tomor / row»). Ahora baja entera a la línea de abajo.
    FlowRow(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(
            text = formatDisplayDate(value),
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.align(Alignment.CenterVertically),
        )
        if (relative.isNotBlank()) {
            Text(
                text = relative,
                style = MaterialTheme.typography.labelMedium,
                color = textColor,
                maxLines = 1,
                softWrap = false,
                modifier = Modifier
                    .align(Alignment.CenterVertically)
                    .clip(RoundedCornerShape(50))
                    .background(backgroundColor)
                    .padding(horizontal = 8.dp, vertical = 2.dp),
            )
        }
    }
}

/**
 * Elegir la fecha y la hora de una tarjeta: primero el calendario, luego el reloj.
 *
 * [onValueChange] recibe el instante en ISO-8601, o `null` al pulsar «Clear» — que el repositorio
 * convierte en `Patch.Set(null)`, distinto de «no toques esto» (ver CARD-PUT-001). El botón de
 * borrar sólo sale si ya había fecha.
 */
@OptIn(ExperimentalMaterial3Api::class, kotlin.time.ExperimentalTime::class)
@Composable
fun CardDateTimePickerDialog(
    value: String?,
    onValueChange: (String?) -> Unit,
    onDismiss: () -> Unit,
) {
    val parsed = remember(value) { parseDateTime(value) }
    var pickedDate by remember(value) { mutableStateOf(parsed?.date) }
    var showTimePicker by remember { mutableStateOf(false) }

    if (!showTimePicker) {
        val today = kotlin.time.Clock.System.now()
            .toLocalDateTime(TimeZone.currentSystemDefault()).date
        val initialDate = pickedDate ?: today
        val datePickerState = rememberDatePickerState(
            initialSelectedDateMillis = initialDate.atStartOfDayIn(TimeZone.UTC).toEpochMilliseconds()
        )

        DatePickerDialog(
            onDismissRequest = onDismiss,
            confirmButton = {
                TextButton(
                    onClick = {
                        datePickerState.selectedDateMillis?.let { millis ->
                            pickedDate = Instant.fromEpochMilliseconds(millis)
                                .toLocalDateTime(TimeZone.UTC).date
                            showTimePicker = true
                        }
                    }
                ) {
                    Text("Next")
                }
            },
            dismissButton = {
                Row {
                    if (value != null) {
                        TextButton(
                            onClick = {
                                onValueChange(null)
                                onDismiss()
                            }
                        ) {
                            Text("Clear")
                        }
                    }
                    TextButton(onClick = onDismiss) { Text("Cancel") }
                }
            }
        ) {
            DatePicker(state = datePickerState)
        }
    } else {
        val initialTime = parsed?.time ?: LocalTime(8, 0)
        val timePickerState = rememberTimePickerState(
            initialHour = initialTime.hour,
            initialMinute = initialTime.minute,
            is24Hour = true
        )

        AlertDialog(
            onDismissRequest = onDismiss,
            title = { Text("Select time") },
            text = {
                Box(
                    modifier = Modifier.fillMaxWidth(),
                    contentAlignment = Alignment.Center
                ) {
                    TimePicker(state = timePickerState)
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        pickedDate?.let { date ->
                            val time = LocalTime(timePickerState.hour, timePickerState.minute)
                            val instant = LocalDateTime(date, time)
                                .toInstant(TimeZone.currentSystemDefault())
                            onValueChange(instant.toString())
                        }
                        onDismiss()
                    }
                ) {
                    Text("Confirm")
                }
            },
            dismissButton = {
                TextButton(onClick = { showTimePicker = false }) { Text("Back") }
            }
        )
    }
}

@OptIn(kotlin.time.ExperimentalTime::class)
private fun parseDateTime(value: String?): LocalDateTime? {
    if (value.isNullOrBlank()) return null
    return try {
        Instant.parse(value).toLocalDateTime(TimeZone.currentSystemDefault())
    } catch (e: Exception) {
        null
    }
}

/** «dd/MM/yyyy, HH:mm». */
@OptIn(kotlin.time.ExperimentalTime::class)
internal fun formatDisplayDate(dateString: String?): String {
    val localDateTime = parseDateTime(dateString) ?: return dateString.orEmpty()

    val day = localDateTime.dayOfMonth.toString().padStart(2, '0')
    val month = localDateTime.monthNumber.toString().padStart(2, '0')
    val year = localDateTime.year
    val hour = localDateTime.hour.toString().padStart(2, '0')
    val minute = localDateTime.minute.toString().padStart(2, '0')

    return "$day/$month/$year, $hour:$minute"
}
