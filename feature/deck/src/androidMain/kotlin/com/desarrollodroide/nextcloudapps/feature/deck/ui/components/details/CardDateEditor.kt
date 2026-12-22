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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.desarrollodroide.nextcloudapps.deck.R
import com.desarrollodroide.nextcloudapps.feature.deck.utils.DateColors
import com.desarrollodroide.nextcloudapps.feature.deck.utils.DateUtils
import com.desarrollodroide.nextcloudapps.feature.ui.text.asString
import com.desarrollodroide.nextcloudapps.ui.R as UiR
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.number
import kotlinx.datetime.atStartOfDayIn
import kotlinx.datetime.toInstant
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Instant

/**
 * A date's value in the attribute panel: the date in bold and, beside it, how long is left
 * ("in 9 days") in a pill tinted by proximity (overdue = red, today = orange…).
 *
 * It is only the VALUE: no header and no remove button. The panel row provides the icon and
 * name, and [CardDateTimePickerDialog] handles editing, which also allows clearing it.
 */
@Composable
fun CardDateValue(
    value: String,
    modifier: Modifier = Modifier,
) {
    val (backgroundColor, textColor) = DateColors.getDateColors(value)
    val relative = DateUtils.formatRelativeTime(value)?.asString()

    // FlowRow and the pill without cuts: with a large font scale both do not fit on one line and the pill would split
    // the word ("tomor / row"). This way it drops whole to the next line.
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
        if (relative != null) {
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
 * Picks the date and time of a card: the calendar first, then the clock.
 *
 * [onValueChange] receives the instant in ISO-8601, or `null` on "Clear", which the repository
 * turns into `Patch.Set(null)`, different from "do not touch this". The clear button only
 * appears if there was already a date.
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
                    Text(stringResource(R.string.deck_next))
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
                            Text(stringResource(UiR.string.common_clear))
                        }
                    }
                    TextButton(onClick = onDismiss) { Text(stringResource(UiR.string.common_cancel)) }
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
            title = { Text(stringResource(R.string.deck_select_time)) },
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
                    Text(stringResource(R.string.deck_confirm))
                }
            },
            dismissButton = {
                TextButton(onClick = { showTimePicker = false }) { Text(stringResource(UiR.string.common_back)) }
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

/** "dd/MM/yyyy, HH:mm". */
@OptIn(kotlin.time.ExperimentalTime::class)
internal fun formatDisplayDate(dateString: String?): String {
    val localDateTime = parseDateTime(dateString) ?: return dateString.orEmpty()

    val day = localDateTime.day.toString().padStart(2, '0')
    val month = localDateTime.month.number.toString().padStart(2, '0')
    val year = localDateTime.year
    val hour = localDateTime.hour.toString().padStart(2, '0')
    val minute = localDateTime.minute.toString().padStart(2, '0')

    return "$day/$month/$year, $hour:$minute"
}
