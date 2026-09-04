package com.desarrollodroide.nextcloudapps.feature.deck.ui.components.details

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CalendarToday
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Event
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.desarrollodroide.nextcloudapps.feature.deck.utils.DateColors
import com.desarrollodroide.nextcloudapps.feature.deck.utils.DateUtils
import kotlinx.datetime.*

/**
 * A card's due date: a date+time picker whose chip is tinted by proximity (overdue → red, …).
 */
@Composable
fun DueDateSection(
    dueDate: String?,
    onDueDateChange: (String?) -> Unit,
    modifier: Modifier = Modifier,
    isReadOnly: Boolean = false,
    inContainer: Boolean = true
) {
    CardDateSection(
        label = "Due date",
        addLabel = "+ Add due date",
        removeDescription = "Remove due date",
        headerIcon = Icons.Outlined.Schedule,
        value = dueDate,
        onValueChange = onDueDateChange,
        chipColors = { DateColors.getDateColors(it) },
        modifier = modifier,
        inContainer = inContainer,
        isReadOnly = isReadOnly
    )
}

/**
 * A card's start date (Deck 1.18.0+).
 *
 * Deliberately does NOT reuse the due-date proximity colours: a start date in the past is normal
 * (the task has started), so red/orange would read as a warning. Neutral chip instead.
 */
@Composable
fun StartDateSection(
    startDate: String?,
    onStartDateChange: (String?) -> Unit,
    modifier: Modifier = Modifier,
    isReadOnly: Boolean = false,
    inContainer: Boolean = true
) {
    CardDateSection(
        label = "Start date",
        addLabel = "+ Add start date",
        removeDescription = "Remove start date",
        headerIcon = Icons.Outlined.Event,
        value = startDate,
        onValueChange = onStartDateChange,
        chipColors = {
            MaterialTheme.colorScheme.secondaryContainer to MaterialTheme.colorScheme.onSecondaryContainer
        },
        modifier = modifier,
        isReadOnly = isReadOnly
    )
}

/**
 * Shared implementation for the card's date sections (due date / start date): shows the current
 * value as a tappable chip with a clear button, or an "add" button when unset. Editing opens a
 * date picker followed by a time picker, and emits an ISO-8601 instant.
 *
 * `onValueChange(null)` clears the date — the repository turns that into `Patch.Set(null)`, which
 * is distinct from "leave it alone" (see CARD-PUT-001).
 */
@OptIn(ExperimentalMaterial3Api::class, kotlin.time.ExperimentalTime::class)
@Composable
private fun CardDateSection(
    label: String,
    addLabel: String,
    removeDescription: String,
    headerIcon: ImageVector,
    value: String?,
    onValueChange: (String?) -> Unit,
    chipColors: @Composable (String) -> Pair<Color, Color>,
    modifier: Modifier = Modifier,
    isReadOnly: Boolean = false,
    /**
     * `false` = sin `Card` propia: la sección va agrupada con otras dentro de un panel común,
     * como en el lienzo, donde DUE y ASSIGNED TO comparten panel separados por una línea. Cada
     * una con su tarjeta daba una tira de cajitas.
     */
    inContainer: Boolean = true
) {
    var showDatePicker by remember { mutableStateOf(false) }
    var showTimePicker by remember { mutableStateOf(false) }
    var selectedDate by remember { mutableStateOf<LocalDate?>(null) }
    var selectedTime by remember { mutableStateOf<LocalTime?>(null) }

    // Parse the existing value
    LaunchedEffect(value) {
        if (value != null) {
            try {
                val instant = Instant.parse(value)
                val localDateTime = instant.toLocalDateTime(TimeZone.currentSystemDefault())
                selectedDate = localDateTime.date
                selectedTime = localDateTime.time
            } catch (e: Exception) {
                selectedDate = null
                selectedTime = null
            }
        } else {
            selectedDate = null
            selectedTime = null
        }
    }

    // Con `inContainer` la sección pone su propia tarjeta; sin él, sólo su contenido, y la
    // tarjeta la pone quien la agrupa.
    val body: @Composable () -> Unit = {
        Column(
            modifier = Modifier.padding(16.dp)
        ) {
            // Header
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(bottom = 8.dp)
            ) {
                Icon(
                    imageVector = headerIcon,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = label,
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp
                )
            }

            if (value != null) {
                val (backgroundColor, textColor) = chipColors(value)

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(backgroundColor)
                            .then(
                                if (!isReadOnly) Modifier.clickable { showDatePicker = true }
                                else Modifier
                            )
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.CalendarToday,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                            tint = textColor
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = formatDisplayDate(value),
                            color = textColor,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }

                    // Clear button (only when editable)
                    if (!isReadOnly) {
                        IconButton(
                            onClick = { onValueChange(null) },
                            modifier = Modifier.size(32.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Close,
                                contentDescription = removeDescription,
                                modifier = Modifier.size(18.dp),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            } else if (!isReadOnly) {
                TextButton(
                    onClick = { showDatePicker = true },
                    modifier = Modifier.padding(start = 0.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.CalendarToday,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(addLabel)
                }
            }
        }
    }

    if (inContainer) {
        Card(
            modifier = modifier
                .fillMaxWidth()
                .padding(bottom = 16.dp),
            shape = RoundedCornerShape(28.dp),
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surfaceContainerLow
            )
        ) { body() }
    } else {
        Box(modifier = modifier.fillMaxWidth()) { body() }
    }

    // Date Picker Dialog
    if (showDatePicker) {
        val today = kotlin.time.Clock.System.now().toLocalDateTime(TimeZone.currentSystemDefault()).date
        val initialDate = selectedDate ?: today

        val datePickerState = rememberDatePickerState(
            initialSelectedDateMillis = initialDate.atStartOfDayIn(TimeZone.UTC).toEpochMilliseconds()
        )

        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        datePickerState.selectedDateMillis?.let { millis ->
                            val instant = Instant.fromEpochMilliseconds(millis)
                            selectedDate = instant.toLocalDateTime(TimeZone.UTC).date
                            showDatePicker = false
                            showTimePicker = true
                        }
                    }
                ) {
                    Text("Next")
                }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) {
                    Text("Cancel")
                }
            }
        ) {
            DatePicker(state = datePickerState)
        }
    }

    // Time Picker Dialog
    if (showTimePicker && selectedDate != null) {
        val initialTime = selectedTime ?: LocalTime(8, 0)
        val timePickerState = rememberTimePickerState(
            initialHour = initialTime.hour,
            initialMinute = initialTime.minute,
            is24Hour = true
        )

        AlertDialog(
            onDismissRequest = { showTimePicker = false },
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
                        selectedTime = LocalTime(timePickerState.hour, timePickerState.minute)
                        showTimePicker = false

                        // Combine date and time and convert to ISO-8601
                        selectedDate?.let { date ->
                            selectedTime?.let { time ->
                                val localDateTime = LocalDateTime(date, time)
                                val instant = localDateTime.toInstant(TimeZone.currentSystemDefault())
                                onValueChange(instant.toString())
                            }
                        }
                    }
                ) {
                    Text("Confirm")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        showTimePicker = false
                        selectedDate = null
                    }
                ) {
                    Text("Cancel")
                }
            }
        )
    }
}

/**
 * Format date for display: "dd/MM/yyyy, HH:mm"
 */
@OptIn(kotlin.time.ExperimentalTime::class)
private fun formatDisplayDate(dateString: String?): String {
    if (dateString.isNullOrBlank()) return ""

    return try {
        val instant = Instant.parse(dateString)
        val localDateTime = instant.toLocalDateTime(TimeZone.currentSystemDefault())

        val day = localDateTime.dayOfMonth.toString().padStart(2, '0')
        val month = localDateTime.monthNumber.toString().padStart(2, '0')
        val year = localDateTime.year
        val hour = localDateTime.hour.toString().padStart(2, '0')
        val minute = localDateTime.minute.toString().padStart(2, '0')

        "$day/$month/$year, $hour:$minute"
    } catch (e: Exception) {
        dateString
    }
}
