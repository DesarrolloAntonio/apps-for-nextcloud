package com.desarrollodroide.nextcloudapps.feature.cospend.ui.bill

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.desarrollodroide.nextcloudapps.cospend.R
import com.desarrollodroide.nextcloudapps.feature.cospend.ui.common.CategoryIcon
import com.desarrollodroide.nextcloudapps.feature.cospend.ui.common.text
import com.desarrollodroide.nextcloudapps.feature.ui.components.exposeTestTags
import com.desarrollodroide.nextcloudapps.model.cospend.CospendLabel
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import com.desarrollodroide.nextcloudapps.ui.R as UiR

/** The categories or the payment modes of a project, to choose one or none. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun LabelSheet(
    title: String,
    none: String,
    labels: List<CospendLabel>,
    selectedId: Long,
    onDismiss: () -> Unit,
    onChoose: (Long) -> Unit,
) = ModalBottomSheet(
    onDismissRequest = onDismiss,
    sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
) {
    val choose = { id: Long ->
        onChoose(id)
        onDismiss()
    }
    LazyColumn(Modifier.exposeTestTags().navigationBarsPadding()) {
        item {
            Text(
                title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(start = 24.dp, end = 24.dp, bottom = 8.dp)
            )
        }
        items(labels, key = { it.id }) { LabelRow(it, it.text(), it.id == selectedId) { choose(it.id) } }
        // With an id that is not in the project any more, none is chosen.
        item { LabelRow(null, none, labels.none { it.id == selectedId }) { choose(CospendLabel.NONE_ID) } }
    }
}

@Composable
private fun LabelRow(label: CospendLabel?, name: String, isSelected: Boolean, onClick: () -> Unit) = Row(
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(16.dp),
    modifier = Modifier
        .fillMaxWidth()
        .selectable(isSelected, role = Role.RadioButton, onClick = onClick)
        .heightIn(min = 60.dp)
        .padding(horizontal = 24.dp, vertical = 6.dp)
        .testTag("co_label_${label?.id ?: 0}")
) {
    CategoryIcon(label, size = 40.dp)
    Text(name, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
    if (isSelected) Icon(Icons.Filled.Check, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun DayDialog(day: LocalDate, onDismiss: () -> Unit, onChoose: (LocalDate) -> Unit) {
    // The picker goes by days of UTC, wherever the device is.
    val picker = rememberDatePickerState(day.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli())
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton({
                picker.selectedDateMillis?.let { millis ->
                    onChoose(Instant.ofEpochMilli(millis).atZone(ZoneOffset.UTC).toLocalDate())
                }
                onDismiss()
            }) { Text(stringResource(R.string.cospend_choose)) }
        },
        dismissButton = { TextButton(onDismiss) { Text(stringResource(UiR.string.common_cancel)) } }
    ) { DatePicker(picker) }
}
