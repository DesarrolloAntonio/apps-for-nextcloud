package com.desarrollodroide.nextcloudapps.feature.tripbook.ui.trips

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.PhotoAlbum
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.desarrollodroide.nextcloudapps.feature.tripbook.ui.common.dateRangeText
import com.desarrollodroide.nextcloudapps.feature.tripbook.ui.models.ImportStep
import com.desarrollodroide.nextcloudapps.feature.tripbook.ui.models.TripImportUiState
import com.desarrollodroide.nextcloudapps.feature.tripbook.viewmodel.TripImportViewModel
import com.desarrollodroide.nextcloudapps.feature.ui.components.AttributePanel
import com.desarrollodroide.nextcloudapps.feature.ui.components.AttributeRow
import com.desarrollodroide.nextcloudapps.feature.ui.components.ExpressiveShape
import com.desarrollodroide.nextcloudapps.feature.ui.components.TopBarButton
import com.desarrollodroide.nextcloudapps.feature.ui.components.exposeTestTags
import com.desarrollodroide.nextcloudapps.feature.ui.text.asString
import com.desarrollodroide.nextcloudapps.model.tripbook.PhotoFolder
import com.desarrollodroide.nextcloudapps.model.tripbook.PhotoSource
import com.desarrollodroide.nextcloudapps.model.tripbook.TripDraft
import com.desarrollodroide.nextcloudapps.tripbook.R
import com.desarrollodroide.nextcloudapps.ui.R as UiR
import org.koin.compose.viewmodel.koinViewModel

/** The places the photos of a trip can come from. */
@Composable
fun ImportSources(onChoose: (ImportStep) -> Unit, modifier: Modifier = Modifier) {
    AttributePanel(modifier) {
        SourceRow(
            Icons.Filled.PhotoAlbum, R.string.tripbook_from_an_album, R.string.tripbook_from_an_album_hint,
            ExpressiveShape.Cookie, "tb_import_albums"
        ) { onChoose(ImportStep.ALBUMS) }
        SourceRow(
            Icons.Filled.Folder, R.string.tripbook_from_a_folder, R.string.tripbook_from_a_folder_hint,
            ExpressiveShape.Clover, "tb_import_folders"
        ) { onChoose(ImportStep.FOLDERS) }
        SourceRow(
            Icons.Filled.PhotoLibrary, R.string.tripbook_from_immich, R.string.tripbook_from_immich_hint,
            ExpressiveShape.Flower, "tb_import_immich"
        ) { onChoose(ImportStep.IMMICH) }
    }
}

@Composable
private fun SourceRow(icon: ImageVector, title: Int, hint: Int, shape: ExpressiveShape, tag: String, onClick: () -> Unit) =
    AttributeRow(
        icon = icon,
        label = stringResource(hint),
        testTag = tag,
        restShape = shape,
        trailing = {},
        modifier = Modifier.clickable(role = Role.Button, onClick = onClick)
    ) { Text(stringResource(title), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold) }

/**
 * Brings photos into the trip with [tripId], or into a new one made as [draft]. The photos stay where they are.
 *
 * @param initialStep where from, if it has been chosen already.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TripImportSheet(
    tripId: String?,
    draft: TripDraft,
    initialStep: ImportStep?,
    onDismiss: () -> Unit,
    onDone: (tripId: String) -> Unit,
) {
    val viewModel = koinViewModel<TripImportViewModel>()
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    var isOpened by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        // Once: a rotation in the middle of the folders does not go back to the start.
        if (!isOpened) {
            isOpened = true
            viewModel.open()
            initialStep?.let(viewModel::choose)
        }
    }
    // Closed, or left behind with its screen: an import goes on, and if it fails it is told somewhere else.
    DisposableEffect(viewModel) {
        viewModel.sheetShown()
        onDispose { viewModel.sheetGone() }
    }
    LaunchedEffect(state.result) { viewModel.takeResult()?.let { (id, _) -> onDone(id) } }
    val choose = { source: PhotoSource -> viewModel.import(source, tripId, draft) }
    ModalBottomSheet(
        onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ) {
        BackHandler(enabled = state.step != null) { if (!viewModel.back()) onDismiss() }
        Column(
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.exposeTestTags().navigationBarsPadding().padding(horizontal = 16.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (state.step != null && !state.isImporting) {
                    TopBarButton(
                        Icons.AutoMirrored.Filled.ArrowBack, stringResource(UiR.string.common_back),
                        onClick = { if (!viewModel.back()) onDismiss() }
                    )
                }
                Text(
                    state.folder?.name ?: stringResource(state.step.title),
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(start = 8.dp)
                )
            }
            state.error?.let { error ->
                Text(error.asString(), color = MaterialTheme.colorScheme.error)
                if (state.step != null && !state.isImporting) {
                    TextButton(onClick = viewModel::retry) { Text(stringResource(UiR.string.common_try_again)) }
                }
            }
            when {
                state.isImporting -> Waiting(stringResource(R.string.tripbook_importing))
                state.isLoading -> Waiting(null)
                else -> when (state.step) {
                    null -> ImportSources(viewModel::choose, Modifier.padding(bottom = 16.dp))
                    ImportStep.ALBUMS -> Albums(state, choose)
                    ImportStep.FOLDERS -> Folders(state, viewModel::openFolder, choose)
                    ImportStep.IMMICH -> Immich(state, choose)
                }
            }
        }
    }
}

private val ImportStep?.title: Int
    get() = when (this) {
        null -> R.string.tripbook_add_photos
        ImportStep.ALBUMS -> R.string.tripbook_from_an_album
        ImportStep.FOLDERS -> R.string.tripbook_from_a_folder
        ImportStep.IMMICH -> R.string.tripbook_from_immich
    }

@Composable
private fun Waiting(text: String?) = Column(
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.spacedBy(16.dp),
    modifier = Modifier.fillMaxWidth().padding(vertical = 48.dp)
) {
    CircularProgressIndicator()
    text?.let { Text(it, style = MaterialTheme.typography.bodyLarge) }
}

@Composable
private fun Choices(empty: Int, isEmpty: Boolean, content: LazyListScope.() -> Unit) {
    if (isEmpty) {
        Box(Modifier.fillMaxWidth().padding(vertical = 48.dp), Alignment.Center) {
            Text(stringResource(empty), color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    } else {
        LazyColumn(Modifier.heightIn(max = 520.dp).padding(bottom = 16.dp), content = content)
    }
}

@Composable
private fun Choice(icon: ImageVector, title: String, hint: String?, tag: String, onClick: () -> Unit) = ListItem(
    headlineContent = { Text(title) },
    supportingContent = hint?.let { { Text(it) } },
    leadingContent = { Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
    colors = ListItemDefaults.colors(containerColor = Color.Transparent),
    modifier = Modifier.clip(RoundedCornerShape(16.dp)).clickable(role = Role.Button, onClick = onClick).testTag(tag)
)

@Composable
private fun photosText(count: Int): String = pluralStringResource(R.plurals.tripbook_photos_count, count, count)

@Composable
private fun Albums(state: TripImportUiState, onChoose: (PhotoSource) -> Unit) =
    Choices(R.string.tripbook_no_albums, state.albums.isEmpty()) {
        items(state.albums, key = { it.name }) { album ->
            Choice(Icons.Filled.PhotoAlbum, album.name, photosText(album.count), "tb_album_${album.name}") {
                onChoose(PhotoSource.Album(album.name))
            }
        }
    }

@Composable
private fun Folders(state: TripImportUiState, onOpen: (PhotoFolder) -> Unit, onChoose: (PhotoSource) -> Unit) {
    state.folder?.let { folder ->
        Button(
            onClick = { onChoose(PhotoSource.Folder(folder)) },
            modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp).testTag("tb_use_folder")
        ) { Text(stringResource(R.string.tripbook_use_this_folder)) }
        Text(
            stringResource(R.string.tripbook_use_this_folder_hint),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
    Choices(R.string.tripbook_no_folders, state.folders.isEmpty()) {
        items(state.folders, key = { it.fileId }) { folder ->
            Choice(Icons.Filled.Folder, folder.name, null, "tb_folder_${folder.name}") { onOpen(folder) }
        }
    }
}

@Composable
private fun Immich(state: TripImportUiState, onChoose: (PhotoSource) -> Unit) {
    if (!state.isImmichConnected) {
        Text(
            stringResource(R.string.tripbook_immich_not_connected),
            style = MaterialTheme.typography.bodyLarge,
            modifier = Modifier.padding(bottom = 32.dp)
        )
        return
    }
    var isChoosingDates by rememberSaveable { mutableStateOf(false) }
    Button(onClick = { isChoosingDates = true }, modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)) {
        Icon(Icons.Filled.DateRange, contentDescription = null, modifier = Modifier.size(20.dp))
        Text(stringResource(R.string.tripbook_by_dates), Modifier.padding(start = 8.dp))
    }
    Choices(R.string.tripbook_no_albums, state.immichAlbums.isEmpty()) {
        items(state.immichAlbums, key = { it.id }) { album ->
            val dates = dateRangeText(album.startDate?.take(DATE), album.endDate?.take(DATE))
            val hint = listOfNotNull(photosText(album.assetCount), dates)
            Choice(Icons.Filled.PhotoAlbum, album.name, hint.joinToString(" · "), "tb_immich_${album.id}") {
                onChoose(PhotoSource.Immich(album))
            }
        }
    }
    if (isChoosingDates) {
        DateRangeDialog(null, null, onDismiss = { isChoosingDates = false }) { from, to ->
            isChoosingDates = false
            onChoose(PhotoSource.ImmichDates(from, to))
        }
    }
}

private const val DATE = 10
