package com.desarrollodroide.nextcloudapps.feature.tripbook.ui.places

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.desarrollodroide.nextcloudapps.feature.tripbook.ui.common.CategoryStyle
import com.desarrollodroide.nextcloudapps.feature.tripbook.ui.common.durationText
import com.desarrollodroide.nextcloudapps.feature.tripbook.ui.common.name
import com.desarrollodroide.nextcloudapps.feature.tripbook.ui.common.style
import com.desarrollodroide.nextcloudapps.feature.tripbook.ui.map.LocationPicker
import com.desarrollodroide.nextcloudapps.feature.tripbook.ui.map.point
import com.desarrollodroide.nextcloudapps.feature.tripbook.ui.models.TripbookUiState
import com.desarrollodroide.nextcloudapps.feature.ui.components.ExpressiveAccent
import com.desarrollodroide.nextcloudapps.feature.ui.components.ExpressiveShape
import com.desarrollodroide.nextcloudapps.feature.ui.components.exposeTestTags
import com.desarrollodroide.nextcloudapps.model.tripbook.BuiltInCategory
import com.desarrollodroide.nextcloudapps.model.tripbook.CategoryLook
import com.desarrollodroide.nextcloudapps.model.tripbook.GeoPoint
import com.desarrollodroide.nextcloudapps.model.tripbook.HomePoint
import com.desarrollodroide.nextcloudapps.model.tripbook.PlaceFilter
import com.desarrollodroide.nextcloudapps.tripbook.R
import com.desarrollodroide.nextcloudapps.ui.R as UiR
import kotlinx.coroutines.launch

/** The filters change the list behind the sheet at once, so that the button can say how many places are left. */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun PlaceFiltersSheet(
    state: TripbookUiState,
    onFilterChange: (PlaceFilter) -> Unit,
    onClear: () -> Unit,
    onNewCollection: () -> Unit,
    onHomeChange: (HomePoint?) -> Unit,
    onDismiss: () -> Unit,
) {
    val filter = state.filter
    val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    var isChoosingHome by rememberSaveable { mutableStateOf(false) }
    if (isChoosingHome) {
        LocationPicker(
            initial = state.library.settings.home?.let { GeoPoint(it.lat, it.lon) },
            nearby = state.library.places.mapNotNull { it.place.point },
            style = HOME_STYLE,
            onDismiss = { isChoosingHome = false },
            onChoose = {
                isChoosingHome = false
                onHomeChange(HomePoint(it.latitude, it.longitude))
            }
        )
    }
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheet) {
        Column(
            verticalArrangement = Arrangement.spacedBy(18.dp),
            modifier = Modifier
                .exposeTestTags()
                .weight(1f, fill = false)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    stringResource(R.string.tripbook_filters),
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f)
                )
                TextButton(onClick = onClear, enabled = filter.isActive) {
                    Text(stringResource(R.string.tripbook_clear_all))
                }
            }
            Section(stringResource(R.string.tripbook_drive_time_from_home)) {
                val home = state.library.settings.home
                if (home != null) {
                    DriveTimeSlider(filter.maxDriveMinutes) { onFilterChange(filter.copy(maxDriveMinutes = it)) }
                } else {
                    Text(stringResource(R.string.tripbook_home_hint), style = MaterialTheme.typography.bodyMedium)
                }
                Row {
                    TextButton(onClick = { isChoosingHome = true }, modifier = Modifier.testTag("tb_home")) {
                        Text(stringResource(if (home == null) R.string.tripbook_set_home else R.string.tripbook_change_home))
                    }
                    if (home != null) {
                        TextButton(onClick = { onHomeChange(null) }) { Text(stringResource(R.string.tripbook_remove_home)) }
                    }
                }
            }
            Section(stringResource(R.string.tripbook_category)) {
                val looks = BuiltInCategory.entries.map { CategoryLook(it, null) } +
                    state.library.categories.map { CategoryLook(null, it) }
                Chips {
                    looks.forEach { look ->
                        val isOn = look.key in filter.categories
                        AppChip(
                            text = look.style.emoji?.let { "$it ${look.name()}" } ?: look.name(),
                            selected = isOn,
                            icon = look.style.icon,
                            onClick = {
                                val keys = if (isOn) filter.categories - look.key else filter.categories + look.key
                                onFilterChange(filter.copy(categories = keys))
                            },
                            modifier = Modifier.testTag("tb_filter_category_${look.key}")
                        )
                    }
                }
            }
            Section(stringResource(R.string.tripbook_rating)) {
                Chips {
                    (2..MAX_STARS).forEach { stars ->
                        val isOn = filter.minRating == stars
                        val spoken = pluralStringResource(R.plurals.tripbook_at_least_stars, stars, stars)
                        AppChip(
                            text = if (stars == MAX_STARS) "$stars" else "$stars+",
                            selected = isOn,
                            icon = Icons.Filled.Star,
                            onClick = { onFilterChange(filter.copy(minRating = stars.takeIf { !isOn })) },
                            modifier = Modifier.semantics { contentDescription = spoken }
                        )
                    }
                }
            }
            Section(stringResource(R.string.tripbook_collection)) {
                Chips {
                    state.library.collections.forEach { item ->
                        val isOn = filter.collectionId == item.id
                        AppChip(
                            text = item.collection.name,
                            selected = isOn,
                            icon = Icons.Outlined.Folder,
                            onClick = { onFilterChange(filter.copy(collectionId = item.id.takeIf { !isOn })) }
                        )
                    }
                    AssistChip(
                        onClick = onNewCollection,
                        label = { Text(stringResource(R.string.tripbook_new_collection)) },
                        leadingIcon = { Icon(Icons.Filled.Add, contentDescription = null) },
                        modifier = Modifier.testTag("tb_new_collection")
                    )
                }
            }
            if (state.library.tags.isNotEmpty()) {
                Section(stringResource(UiR.string.common_tags)) {
                    Chips {
                        state.library.tags.forEach { tag ->
                            val isOn = tag in filter.tags
                            AppChip(
                                text = tag,
                                selected = isOn,
                                onClick = {
                                    onFilterChange(filter.copy(tags = if (isOn) filter.tags - tag else filter.tags + tag))
                                }
                            )
                        }
                    }
                }
            }
        }
        Button(
            onClick = { scope.launch { sheet.hide() }.invokeOnCompletion { onDismiss() } },
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 16.dp)
                .heightIn(min = 56.dp)
        ) { Text(pluralStringResource(R.plurals.tripbook_show_places, state.places.size, state.places.size)) }
    }
}

@Composable
private fun DriveTimeSlider(minutes: Int?, onChange: (Int?) -> Unit) {
    // The last step is "any": it takes the filter away.
    val initial = minutes?.let { value -> DRIVE_STEPS.indexOfFirst { it >= value } }?.takeIf { it >= 0 }
        ?: DRIVE_STEPS.size
    var position by remember(minutes) { mutableFloatStateOf(initial.toFloat()) }
    val step = DRIVE_STEPS.getOrNull(position.toInt())
    val text = if (step == null) stringResource(R.string.tripbook_any_time)
        else stringResource(R.string.tripbook_up_to, durationText(step * SECONDS))
    val label = stringResource(R.string.tripbook_drive_time_from_home)
    Column {
        Text(text, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
        Slider(
            value = position,
            onValueChange = { position = it },
            onValueChangeFinished = { onChange(DRIVE_STEPS.getOrNull(position.toInt())) },
            valueRange = 0f..DRIVE_STEPS.size.toFloat(),
            steps = DRIVE_STEPS.size - 1,
            modifier = Modifier.semantics {
                contentDescription = label
                stateDescription = text
            }
        )
    }
}

@Composable
private fun Section(title: String, content: @Composable ColumnScope.() -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            title,
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        content()
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Chips(content: @Composable () -> Unit) =
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) { content() }

private val HOME_STYLE = CategoryStyle(Icons.Filled.Home, null, ExpressiveAccent.Gold, ExpressiveShape.Squircle)
private val DRIVE_STEPS = listOf(30, 60, 90, 120, 180, 240, 360, 480)
private const val SECONDS = 60
private const val MAX_STARS = 5
