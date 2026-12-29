package com.desarrollodroide.nextcloudapps.feature.tasks.ui.dialogs

import android.graphics.Color as AndroidColor
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.desarrollodroide.nextcloudapps.feature.tasks.ui.components.colorOf
import com.desarrollodroide.nextcloudapps.model.tasks.NewTaskList
import com.desarrollodroide.nextcloudapps.tasks.R
import com.desarrollodroide.nextcloudapps.ui.R as UiR
import java.util.Locale
import java.util.UUID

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

/** @param onCreate with the same id while this is open: trying again must not make another list. */
@Composable
internal fun NewListSheet(
    isCreating: Boolean,
    error: String?,
    onCreate: (NewTaskList) -> Unit,
    onDismiss: () -> Unit
) {
    val id = rememberSaveable { newListId() }
    ListFormSheet(
        title = stringResource(R.string.tasks_new_list),
        action = stringResource(UiR.string.common_create),
        initialName = "",
        initialColor = FIRST_LIST_COLOR,
        isBusy = isCreating,
        error = error,
        onSave = { name, color -> onCreate(NewTaskList(id, name, color)) },
        onDismiss = onDismiss
    )
}

/** The name and the color of a list, a new one or one there is. */
@Composable
internal fun ListFormSheet(
    title: String,
    action: String,
    initialName: String,
    initialColor: String,
    isBusy: Boolean,
    error: String?,
    onSave: (name: String, color: String) -> Unit,
    onDismiss: () -> Unit
) {
    var name by rememberSaveable { mutableStateOf(initialName) }
    var color by rememberSaveable { mutableStateOf(initialColor) }
    // What is written of a color, which is not one until it is whole.
    var code by rememberSaveable { mutableStateOf(initialColor) }
    var isOther by rememberSaveable { mutableStateOf(COLORS.none { it.hex.equals(initialColor, ignoreCase = true) }) }
    TasksSheet(onDismiss, title = title) {
        OutlinedTextField(
            value = name,
            onValueChange = { name = it },
            label = { Text(stringResource(R.string.tasks_list_name)) },
            singleLine = true,
            isError = error != null,
            supportingText = error?.let { { Text(it) } },
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxWidth()
                .then(if (initialName.isEmpty()) Modifier.focusRequester(rememberFirstFocus()) else Modifier)
                .testTag("tasks_list_name")
        )
        Row(
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.fillMaxWidth().selectableGroup()
        ) {
            COLORS.forEach { option ->
                Swatch(
                    colorOf(option.hex) ?: Color.Unspecified, stringResource(option.name),
                    isSelected = !isOther && option.hex.equals(color, ignoreCase = true)
                ) { color = option.hex; code = option.hex; isOther = false }
            }
            Swatch(
                colorOf(color) ?: Color.Unspecified, stringResource(R.string.tasks_color_other), isSelected = isOther,
                icon = Icons.Outlined.Palette
            ) { isOther = true }
        }
        if (isOther) {
            OtherColor(color) { color = it; code = it }
            OutlinedTextField(
                value = code,
                onValueChange = { text ->
                    code = text.trim().take(CODE_LENGTH)
                    if (CODE.matches(code)) color = code
                },
                label = { Text(stringResource(R.string.tasks_color_code)) },
                singleLine = true,
                isError = !CODE.matches(code),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth().testTag("tasks_color_code")
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End), modifier = Modifier.fillMaxWidth()) {
            TextButton(onClick = onDismiss) { Text(stringResource(UiR.string.common_cancel)) }
            Button(
                onClick = { onSave(name, color) },
                enabled = name.isNotBlank() && !isBusy,
                modifier = Modifier.testTag("tasks_create_list")
            ) { if (isBusy) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp) else Text(action) }
        }
    }
}

/** The tone, how much of it and how bright. */
@Composable
private fun OtherColor(hex: String, onChange: (String) -> Unit) {
    val hsv = remember(hex) { FloatArray(3).also { AndroidColor.colorToHSV(AndroidColor.parseColor(hex), it) } }
    // Without any tone in it, as in a grey, the color does not say which one was chosen.
    var hue by rememberSaveable { mutableFloatStateOf(hsv[0]) }
    fun change(hue: Float = hsv[0], saturation: Float = hsv[1], value: Float = hsv[2]) {
        val chosen = AndroidColor.HSVToColor(floatArrayOf(hue, saturation, value))
        onChange("#%06X".format(Locale.ROOT, chosen and 0xFFFFFF))
    }
    Column {
        val tones = List(7) { Color.hsv(it * 60f % 360f, 0.8f, 0.9f) }
        Band(R.string.tasks_color_tone, hue / TONES, tones) { hue = it * TONES; change(hue = hue) }
        Band(
            R.string.tasks_color_strength, hsv[1], listOf(Color.hsv(hue, 0f, 0.9f), Color.hsv(hue, 1f, 0.9f))
        ) { change(hue = hue, saturation = it) }
        Band(R.string.tasks_color_light, hsv[2], listOf(Color.Black, Color.hsv(hue, hsv[1], 1f))) {
            change(hue = hue, value = it)
        }
    }
}

@Composable
private fun Band(name: Int, value: Float, colors: List<Color>, onChange: (Float) -> Unit) {
    val label = stringResource(name)
    Box(contentAlignment = Alignment.Center) {
        Box(Modifier.fillMaxWidth().height(12.dp).clip(CircleShape).background(Brush.horizontalGradient(colors)))
        Slider(
            value = value.coerceIn(0f, 1f),
            onValueChange = onChange,
            colors = SliderDefaults.colors(
                activeTrackColor = Color.Transparent, inactiveTrackColor = Color.Transparent,
                thumbColor = MaterialTheme.colorScheme.onSurface
            ),
            modifier = Modifier.semantics { contentDescription = label }
        )
    }
}

private const val TONES = 359f
private const val CODE_LENGTH = 7
private val CODE = Regex("#[0-9A-Fa-f]{6}")

@Composable
private fun Swatch(
    color: Color,
    name: String,
    isSelected: Boolean,
    icon: ImageVector? = null,
    onClick: () -> Unit
) {
    Box(
        contentAlignment = Alignment.Center,
        // Seven in a row have to fit in the narrowest phone.
        modifier = Modifier.size(42.dp).clip(CircleShape)
            .selectable(selected = isSelected, role = Role.RadioButton, onClick = onClick)
            .semantics { contentDescription = name }
            .then(if (isSelected) Modifier.border(2.dp, MaterialTheme.colorScheme.onSurface, CircleShape) else Modifier)
            .padding(5.dp)
            .background(color, CircleShape)
    ) {
        val ink = if (color.luminance() > 0.45f) Color.Black else Color.White
        (Icons.Filled.Check.takeIf { isSelected } ?: icon)?.let { Icon(it, contentDescription = null, tint = ink) }
    }
}
