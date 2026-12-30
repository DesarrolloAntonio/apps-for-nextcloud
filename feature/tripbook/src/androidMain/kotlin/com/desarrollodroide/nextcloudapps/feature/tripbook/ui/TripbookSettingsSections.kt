package com.desarrollodroide.nextcloudapps.feature.tripbook.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.desarrollodroide.nextcloudapps.feature.tripbook.ui.places.TagsEditorSheet
import com.desarrollodroide.nextcloudapps.model.tripbook.ImmichStatus
import com.desarrollodroide.nextcloudapps.model.tripbook.PlaceTag
import com.desarrollodroide.nextcloudapps.tripbook.R
import com.desarrollodroide.nextcloudapps.ui.R as UiR

@Composable
private fun Section(title: String, hint: String, content: @Composable () -> Unit) =
    Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
        Text(
            title,
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.semantics { heading() }
        )
        Text(hint, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        content()
    }

/** A field with its button, which is only there to be touched when there is something else in the field. */
@Composable
private fun SavedField(
    label: String,
    saved: String,
    isSaving: Boolean,
    testTag: String,
    onSave: (String) -> Unit,
    keyboardType: KeyboardType = KeyboardType.Text,
    /** What is wrong with what is written, or null. */
    errorOf: @Composable (String) -> String? = { null },
) {
    // With what the server has each time it changes.
    var written by rememberSaveable(saved) { mutableStateOf(saved) }
    val focus = LocalFocusManager.current
    val error = errorOf(written)
    val canSave = !isSaving && written.trim() != saved && written.isNotBlank() && error == null
    fun save() {
        focus.clearFocus()
        onSave(written.trim())
    }
    OutlinedTextField(
        value = written,
        onValueChange = { written = it },
        label = { Text(label) },
        singleLine = true,
        isError = error != null,
        supportingText = error?.let { { Text(it) } },
        shape = RoundedCornerShape(16.dp),
        keyboardOptions = KeyboardOptions(keyboardType = keyboardType, imeAction = ImeAction.Done),
        keyboardActions = KeyboardActions(onDone = { if (canSave) save() else focus.clearFocus() }),
        modifier = Modifier.fillMaxWidth().testTag(testTag)
    )
    Button(onClick = ::save, enabled = canSave, modifier = Modifier.testTag("${testTag}_save")) {
        Text(stringResource(UiR.string.common_save))
    }
}

@Composable
internal fun PhotoFolderSection(folder: String, isSaving: Boolean, onChange: (String) -> Unit) = Section(
    stringResource(R.string.tripbook_photo_folder), stringResource(R.string.tripbook_photo_folder_hint)
) {
    SavedField(stringResource(R.string.tripbook_folder), folder, isSaving, "tb_photo_folder", onChange)
}

@Composable
internal fun MatchRadiusSection(metres: Int, isSaving: Boolean, onChange: (Int) -> Unit) = Section(
    stringResource(R.string.tripbook_match_radius), stringResource(R.string.tripbook_match_radius_hint)
) {
    val limits = stringResource(R.string.tripbook_distance_limits)
    SavedField(
        stringResource(R.string.tripbook_distance_in_metres), "$metres", isSaving, "tb_match_radius",
        onSave = { it.toIntOrNull()?.let(onChange) },
        keyboardType = KeyboardType.Number,
        errorOf = { text -> limits.takeIf { text.isNotBlank() && text.trim().toIntOrNull() !in RADIUS_LIMITS } }
    )
}

@Composable
internal fun TagsSection(tags: List<PlaceTag>, onRename: (PlaceTag, String) -> Unit, onRemove: (PlaceTag) -> Unit) = Section(
    stringResource(UiR.string.common_tags), stringResource(R.string.tripbook_tags_hint)
) {
    var isOpen by rememberSaveable { mutableStateOf(false) }
    if (tags.isEmpty()) {
        Text(stringResource(R.string.tripbook_no_tags), style = MaterialTheme.typography.bodyLarge)
    } else {
        OutlinedButton(onClick = { isOpen = true }, modifier = Modifier.testTag("tb_manage_tags")) {
            Text(stringResource(R.string.tripbook_manage_tags, tags.size))
        }
    }
    if (isOpen) TagsEditorSheet(tags, onRename, onRemove, onDismiss = { isOpen = false })
}

/** Only where the administrator of the server has set an Immich. */
@Composable
internal fun ImmichSection(status: ImmichStatus, isSaving: Boolean, onConnect: (String) -> Unit, onDisconnect: () -> Unit) =
    Section("Immich", stringResource(R.string.tripbook_immich_hint)) {
        // Not kept: it is a secret, and the server never gives it back.
        var key by remember(status.connected) { mutableStateOf("") }
        val focus = LocalFocusManager.current
        if (status.connected) {
            Text(stringResource(R.string.tripbook_immich_connected), style = MaterialTheme.typography.bodyLarge)
        }
        OutlinedTextField(
            value = key,
            onValueChange = { key = it },
            label = { Text(stringResource(R.string.tripbook_immich_key)) },
            singleLine = true,
            visualTransformation = PasswordVisualTransformation(),
            shape = RoundedCornerShape(16.dp),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done),
            modifier = Modifier.fillMaxWidth().testTag("tb_immich_key")
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
                onClick = {
                    focus.clearFocus()
                    onConnect(key)
                },
                enabled = !isSaving && key.isNotBlank(),
                modifier = Modifier.testTag("tb_immich_connect")
            ) { Text(stringResource(R.string.tripbook_connect)) }
            if (status.connected) {
                TextButton(onClick = onDisconnect, enabled = !isSaving, modifier = Modifier.testTag("tb_immich_disconnect")) {
                    Text(stringResource(R.string.tripbook_disconnect), color = MaterialTheme.colorScheme.error)
                }
            }
        }
    }

/** The ones of the server. */
private val RADIUS_LIMITS = 50..5_000
