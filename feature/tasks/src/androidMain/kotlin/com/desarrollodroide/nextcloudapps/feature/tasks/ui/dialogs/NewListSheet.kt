package com.desarrollodroide.nextcloudapps.feature.tasks.ui.dialogs

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.desarrollodroide.nextcloudapps.feature.tasks.ui.components.colorOf
import com.desarrollodroide.nextcloudapps.model.tasks.NewTaskList
import com.desarrollodroide.nextcloudapps.tasks.R
import java.util.UUID
import com.desarrollodroide.nextcloudapps.ui.R as UiR

private class ListColor(val hex: String, val name: Int)

/** All of them let a white sign be read on top. */
private val COLORS = listOf(
    ListColor("#1D7A72", R.string.tasks_color_teal),
    ListColor("#2F75B5", R.string.tasks_color_blue),
    ListColor("#4C8038", R.string.tasks_color_green),
    ListColor("#9A6B08", R.string.tasks_color_gold),
    ListColor("#C2562D", R.string.tasks_color_orange),
    ListColor("#B5447A", R.string.tasks_color_pink)
)

/** The one of the first list, which is created without asking. */
internal val FIRST_LIST_COLOR = COLORS.first().hex

internal fun newListId(): String = UUID.randomUUID().toString()

@Composable
internal fun NewListSheet(
    isCreating: Boolean,
    error: String?,
    onCreate: (NewTaskList) -> Unit,
    onDismiss: () -> Unit
) {
    // The same one while the sheet is open: trying again must not make another list.
    val id = rememberSaveable { newListId() }
    var name by rememberSaveable { mutableStateOf("") }
    var selected by rememberSaveable { mutableIntStateOf(0) }
    TasksSheet(onDismiss, title = stringResource(R.string.tasks_new_list)) {
        OutlinedTextField(
            value = name,
            onValueChange = { name = it },
            label = { Text(stringResource(R.string.tasks_list_name)) },
            singleLine = true,
            isError = error != null,
            supportingText = error?.let { { Text(it) } },
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxWidth().testTag("tasks_list_name")
        )
        Row(
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.fillMaxWidth().selectableGroup()
        ) {
            COLORS.forEachIndexed { index, color ->
                Swatch(color, isSelected = index == selected) { selected = index }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End), modifier = Modifier.fillMaxWidth()) {
            TextButton(onClick = onDismiss) { Text(stringResource(UiR.string.common_cancel)) }
            Button(
                onClick = { onCreate(NewTaskList(id, name, COLORS[selected].hex)) },
                enabled = name.isNotBlank() && !isCreating,
                modifier = Modifier.testTag("tasks_create_list")
            ) {
                if (isCreating) {
                    CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                } else {
                    Text(stringResource(UiR.string.common_create))
                }
            }
        }
    }
}

@Composable
private fun Swatch(color: ListColor, isSelected: Boolean, onClick: () -> Unit) {
    val name = stringResource(color.name)
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier.size(48.dp).clip(CircleShape)
            .selectable(selected = isSelected, role = Role.RadioButton, onClick = onClick)
            .semantics { contentDescription = name }
            .then(if (isSelected) Modifier.border(2.dp, MaterialTheme.colorScheme.onSurface, CircleShape) else Modifier)
            .padding(5.dp)
            .background(colorOf(color.hex) ?: Color.Unspecified, CircleShape)
    ) {
        if (isSelected) Icon(Icons.Filled.Check, contentDescription = null, tint = Color.White)
    }
}
