package com.desarrollodroide.nextcloudapps.feature.tripbook.ui.places

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Place
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.desarrollodroide.nextcloudapps.feature.tripbook.ui.models.PlaceFormUiState
import com.desarrollodroide.nextcloudapps.feature.ui.components.ExpressiveAccent
import com.desarrollodroide.nextcloudapps.feature.ui.components.colors
import com.desarrollodroide.nextcloudapps.feature.ui.components.exposeTestTags
import com.desarrollodroide.nextcloudapps.feature.ui.theme.AppTheme
import com.desarrollodroide.nextcloudapps.feature.ui.theme.ThemePreviews
import com.desarrollodroide.nextcloudapps.model.tripbook.FoundLocation
import com.desarrollodroide.nextcloudapps.model.tripbook.PhotoSuggestion
import com.desarrollodroide.nextcloudapps.tripbook.R
import com.desarrollodroide.nextcloudapps.ui.R as UiR

/** The name of a new place, which can be enough: the server looks on the web for the rest. */
@Composable
internal fun FillInCard(form: PlaceFormUiState, actions: PlaceFormActions) {
    val gold = ExpressiveAccent.Gold.colors()
    val focus = LocalFocusManager.current
    Column(
        verticalArrangement = Arrangement.spacedBy(4.dp),
        modifier = Modifier
            .fillMaxWidth()
            .background(gold.container, RoundedCornerShape(28.dp))
            .padding(start = 4.dp, top = 8.dp, end = 14.dp, bottom = 14.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            TextField(
                value = form.draft.name,
                onValueChange = { text -> actions.onEdit { it.copy(name = text) } },
                label = { Text(stringResource(R.string.tripbook_name)) },
                singleLine = true,
                leadingIcon = { Icon(Icons.Filled.AutoFixHigh, contentDescription = null) },
                textStyle = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                keyboardOptions = KeyboardOptions(
                    capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Done
                ),
                keyboardActions = KeyboardActions(),
                colors = TextFieldDefaults.colors(
                    focusedContainerColor = Color.Transparent,
                    unfocusedContainerColor = Color.Transparent,
                    focusedIndicatorColor = Color.Transparent,
                    unfocusedIndicatorColor = Color.Transparent,
                    focusedTextColor = gold.onContainer,
                    unfocusedTextColor = gold.onContainer,
                    focusedLabelColor = gold.onContainer,
                    unfocusedLabelColor = gold.onContainer,
                    focusedLeadingIconColor = gold.onContainer,
                    unfocusedLeadingIconColor = gold.onContainer,
                    cursorColor = gold.onContainer
                ),
                modifier = Modifier.weight(1f).testTag("tb_place_name")
            )
            Button(
                onClick = {
                    focus.clearFocus()
                    if (form.isFillingIn) actions.onStopFillingIn() else actions.onFillIn()
                },
                enabled = form.draft.name.isNotBlank(),
                colors = ButtonDefaults.buttonColors(containerColor = gold.onContainer, contentColor = gold.container),
                modifier = Modifier.testTag("tb_fill_in")
            ) {
                Text(stringResource(if (form.isFillingIn) R.string.tripbook_stop_filling_in else R.string.tripbook_fill_in))
            }
        }
        if (form.isFillingIn) {
            LinearProgressIndicator(color = gold.onContainer, modifier = Modifier.fillMaxWidth().padding(start = 14.dp))
        }
        Text(
            stringResource(if (form.isFillingIn) R.string.tripbook_filling_in else R.string.tripbook_fill_in_hint),
            style = MaterialTheme.typography.bodySmall,
            color = gold.onContainer,
            modifier = Modifier.padding(start = 14.dp)
        )
    }
}

/** Free photos of the place. The server brings the ones that are chosen, with the name of their author. */
@Composable
internal fun Suggestions(form: PlaceFormUiState, onToggle: (PhotoSuggestion) -> Unit) {
    val primary = MaterialTheme.colorScheme.primary
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            stringResource(R.string.tripbook_suggested_photos),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold
        )
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())
        ) {
            form.suggestions.forEach { photo ->
                val isOn = photo.fullUrl in form.chosenSuggestions
                Box(
                    Modifier
                        .size(width = 132.dp, height = 116.dp)
                        .clip(RoundedCornerShape(20.dp))
                        .background(MaterialTheme.colorScheme.surfaceContainerHighest)
                        .toggleable(isOn, role = Role.Checkbox) { onToggle(photo) }
                ) {
                    // Without the session: it is an image of Wikimedia and not of the user's server.
                    AsyncImage(
                        model = photo.thumbUrl,
                        contentDescription = stringResource(R.string.tripbook_photo_by, photo.author),
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.matchParentSize()
                    )
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(8.dp)
                            .size(26.dp)
                            .background(if (isOn) primary else Color.Black.copy(alpha = 0.35f), CircleShape)
                            .border(2.dp, Color.White, CircleShape)
                    ) {
                        if (isOn) {
                            Icon(Icons.Filled.Check, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                        }
                    }
                }
            }
        }
        Text(
            stringResource(R.string.tripbook_suggested_photos_hint),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

/** What was found for an address, to choose one. Each one looks like what it is, a button, also when it is the only one. */
@Composable
internal fun LocationsDialog(locations: List<FoundLocation>, onChoose: (FoundLocation) -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        modifier = Modifier.exposeTestTags(),
        onDismissRequest = onDismiss,
        title = {
            Text(stringResource(if (locations.isEmpty()) R.string.tripbook_find_address else R.string.tripbook_choose_address))
        },
        text = {
            if (locations.isEmpty()) {
                Text(stringResource(R.string.tripbook_no_address))
            } else {
                LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    itemsIndexed(locations) { index, location ->
                        LocationOption(location, Modifier.testTag("tb_location_$index")) { onChoose(location) }
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(UiR.string.common_cancel)) } }
    )
}

@Composable
private fun LocationOption(location: FoundLocation, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.secondaryContainer,
        modifier = modifier.fillMaxWidth()
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)
        ) {
            Icon(Icons.Filled.Place, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            Column(Modifier.weight(1f)) {
                Text(location.title, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
                if (location.area.isNotEmpty()) {
                    Text(
                        location.area,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Icon(
                Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@ThemePreviews
@Composable
private fun LocationsDialogPreview() = AppTheme {
    LocationsDialog(listOf(FoundLocation(label = "Getreidegasse, Altstadt, Salzburg, 5020, Austria")), {}, {})
}
