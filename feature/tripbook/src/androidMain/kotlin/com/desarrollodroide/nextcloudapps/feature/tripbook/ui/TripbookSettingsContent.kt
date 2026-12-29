package com.desarrollodroide.nextcloudapps.feature.tripbook.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddLocationAlt
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import com.desarrollodroide.nextcloudapps.feature.tripbook.ui.common.CategoryStyle
import com.desarrollodroide.nextcloudapps.feature.tripbook.ui.common.PreviewData
import com.desarrollodroide.nextcloudapps.feature.tripbook.ui.map.LocationPicker
import com.desarrollodroide.nextcloudapps.feature.tripbook.ui.map.PlaceMiniMap
import com.desarrollodroide.nextcloudapps.feature.tripbook.ui.models.AddressSearchUiState
import com.desarrollodroide.nextcloudapps.feature.tripbook.ui.places.LocationsDialog
import com.desarrollodroide.nextcloudapps.feature.ui.components.AppPane
import com.desarrollodroide.nextcloudapps.feature.ui.components.AppPaneBar
import com.desarrollodroide.nextcloudapps.feature.ui.components.ConfirmDeleteDialog
import com.desarrollodroide.nextcloudapps.feature.ui.components.ExpressiveAccent
import com.desarrollodroide.nextcloudapps.feature.ui.components.ExpressiveShape
import com.desarrollodroide.nextcloudapps.feature.ui.text.asString
import com.desarrollodroide.nextcloudapps.feature.ui.theme.AppTheme
import com.desarrollodroide.nextcloudapps.feature.ui.theme.ThemePreviews
import com.desarrollodroide.nextcloudapps.model.tripbook.GeoPoint
import com.desarrollodroide.nextcloudapps.model.tripbook.HomePoint
import com.desarrollodroide.nextcloudapps.model.tripbook.ImmichStatus
import com.desarrollodroide.nextcloudapps.model.tripbook.PlaceTag
import com.desarrollodroide.nextcloudapps.model.tripbook.TripbookSettings
import com.desarrollodroide.nextcloudapps.tripbook.R

data class TripbookSettingsActions(
    val onQueryChange: (String) -> Unit,
    val onSearch: () -> Unit,
    /** The found ones are closed without choosing any. */
    val onCloseFound: () -> Unit,
    /** Null takes it away. */
    val onHomeChange: (HomePoint?) -> Unit,
    val onPhotoFolderChange: (String) -> Unit,
    val onMatchRadiusChange: (Int) -> Unit,
    val onRenameTag: (PlaceTag, String) -> Unit,
    val onRemoveTag: (PlaceTag) -> Unit,
    val onConnectImmich: (String) -> Unit,
    val onDisconnectImmich: () -> Unit,
    val onBackClick: () -> Unit,
)

/** What is set once for all of Tripbook. It is kept on the server, so it is the same on the web. */
@Composable
fun TripbookSettingsContent(
    settings: TripbookSettings,
    tags: List<PlaceTag>,
    /** Null while it is not known. */
    immich: ImmichStatus?,
    /** The server is taking what was changed. */
    isSaving: Boolean,
    search: AddressSearchUiState,
    /** Where the places are, to open the map somewhere that makes sense. */
    nearby: List<GeoPoint>,
    actions: TripbookSettingsActions,
) {
    val home = settings.home
    var isChoosingPoint by rememberSaveable { mutableStateOf(false) }
    var isAskingToRemove by rememberSaveable { mutableStateOf(false) }
    val focus = LocalFocusManager.current

    AppPane(
        bar = { AppPaneBar(stringResource(R.string.tripbook_settings), onBackClick = actions.onBackClick) },
        isUnderSystemBar = true
    ) { room ->
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .fillMaxSize()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(room)
                .padding(PaddingValues(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 32.dp))
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(14.dp), modifier = Modifier.widthIn(max = 640.dp)) {
                HomeText(home)
                if (home != null) {
                    PlaceMiniMap(
                        point = GeoPoint(home.lat, home.lon),
                        name = stringResource(R.string.tripbook_home),
                        style = HOME_STYLE,
                        isVisited = false,
                        clickLabel = stringResource(R.string.tripbook_choose_on_map),
                        onClick = { isChoosingPoint = true },
                        modifier = Modifier.fillMaxWidth().height(160.dp)
                    )
                }
                AddressField(search, actions.onQueryChange, onSearch = {
                    // Or the keyboard would cover what is found.
                    focus.clearFocus()
                    actions.onSearch()
                })
                OutlinedButton(
                    onClick = {
                        focus.clearFocus()
                        isChoosingPoint = true
                    },
                    enabled = !isSaving,
                    modifier = Modifier.testTag("tb_home_on_map")
                ) {
                    Icon(Icons.Filled.AddLocationAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                    Text(stringResource(R.string.tripbook_choose_on_map), modifier = Modifier.padding(start = 8.dp))
                }
                if (home != null) {
                    TextButton(
                        onClick = { isAskingToRemove = true },
                        enabled = !isSaving,
                        modifier = Modifier.testTag("tb_remove_home")
                    ) { Text(stringResource(R.string.tripbook_remove_home), color = MaterialTheme.colorScheme.error) }
                }
            }
            Column(
                verticalArrangement = Arrangement.spacedBy(32.dp),
                modifier = Modifier.widthIn(max = 640.dp).padding(top = 32.dp)
            ) {
                PhotoFolderSection(settings.photoFolder, isSaving, actions.onPhotoFolderChange)
                MatchRadiusSection(settings.matchRadiusM, isSaving, actions.onMatchRadiusChange)
                TagsSection(tags, actions.onRenameTag, actions.onRemoveTag)
                if (immich?.configured == true) {
                    ImmichSection(immich, isSaving, actions.onConnectImmich, actions.onDisconnectImmich)
                }
            }
        }
    }

    if (isChoosingPoint) {
        LocationPicker(
            initial = home?.let { GeoPoint(it.lat, it.lon) },
            nearby = nearby,
            style = HOME_STYLE,
            onDismiss = { isChoosingPoint = false },
            onChoose = {
                isChoosingPoint = false
                actions.onHomeChange(HomePoint(it.latitude, it.longitude))
            }
        )
    }
    search.found?.let { found ->
        LocationsDialog(
            locations = found,
            onChoose = { actions.onHomeChange(HomePoint(it.lat, it.lon, it.label)) },
            onDismiss = actions.onCloseFound
        )
    }
    if (isAskingToRemove) {
        ConfirmDeleteDialog(
            title = stringResource(R.string.tripbook_remove_home_question),
            text = stringResource(R.string.tripbook_remove_home_text),
            confirmText = stringResource(R.string.tripbook_remove_home),
            confirmTestTag = "tb_remove_home_confirm",
            onDismiss = { isAskingToRemove = false },
            onConfirm = {
                isAskingToRemove = false
                actions.onHomeChange(null)
            }
        )
    }
}

@Composable
private fun HomeText(home: HomePoint?) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.fillMaxWidth()) {
        Text(
            stringResource(R.string.tripbook_my_home),
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold
        )
        // One that was chosen on the map has no address.
        home?.label?.takeIf(String::isNotBlank)?.let { Text(it, style = MaterialTheme.typography.bodyLarge) }
        Text(
            stringResource(if (home == null) R.string.tripbook_home_hint else R.string.tripbook_home_is_kept),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun AddressField(search: AddressSearchUiState, onQueryChange: (String) -> Unit, onSearch: () -> Unit) {
    val error = search.error
    OutlinedTextField(
        value = search.query,
        onValueChange = onQueryChange,
        label = { Text(stringResource(R.string.tripbook_search_your_address)) },
        singleLine = true,
        isError = error != null,
        supportingText = error?.let { { Text(it.asString()) } },
        shape = RoundedCornerShape(16.dp),
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Search),
        keyboardActions = KeyboardActions(onSearch = { onSearch() }),
        trailingIcon = {
            if (search.isSearching) {
                CircularProgressIndicator(Modifier.size(24.dp))
            } else {
                IconButton(
                    onClick = onSearch,
                    enabled = search.query.isNotBlank(),
                    modifier = Modifier.testTag("tb_home_search")
                ) { Icon(Icons.Filled.Search, stringResource(R.string.tripbook_find_address)) }
            }
        },
        modifier = Modifier.fillMaxWidth().testTag("tb_home_address")
    )
}

private val HOME_STYLE = CategoryStyle(Icons.Filled.Home, null, ExpressiveAccent.Gold, ExpressiveShape.Squircle)

private val previewActions = TripbookSettingsActions({}, {}, {}, {}, {}, {}, { _, _ -> }, {}, {}, {}, {})

@ThemePreviews
@Composable
private fun NoHomePreview() = AppTheme {
    TripbookSettingsContent(
        TripbookSettings(), PreviewData.state.library.tags, ImmichStatus(configured = true), isSaving = false,
        AddressSearchUiState(query = "Main street"), emptyList(), previewActions
    )
}
