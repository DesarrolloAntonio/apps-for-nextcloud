package com.desarrollodroide.nextcloudapps.feature.notes.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Label
import androidx.compose.material.icons.automirrored.filled.LabelOff
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.desarrollodroide.nextcloudapps.feature.notes.ui.models.NotesUiState
import com.desarrollodroide.nextcloudapps.feature.notes.ui.models.countNotes
import com.desarrollodroide.nextcloudapps.feature.notes.ui.models.isShowing
import com.desarrollodroide.nextcloudapps.notes.R

/**
 * Horizontal category filter used by the Compact style (phone). Mirrors the iOS
 * NotesListView chips: a tinted "All" and "Favorites" quick filter, then one neutral
 * chip per category. The three are mutually exclusive because the VM's selectCategory /
 * toggleFavoritesFilter each clear the other filter.
 *
 * @param onCategoryChange null is all the notes and an empty name, the ones without a category.
 */
@Composable
internal fun NoteCategoryChips(
    state: NotesUiState,
    onCategoryChange: (String?) -> Unit,
    onToggleFavorites: () -> Unit,
    modifier: Modifier = Modifier
) {
    val counts = remember(state.allNotes) { countNotes(state.allNotes) }
    LazyRow(
        modifier = modifier.fillMaxWidth(),
        contentPadding = PaddingValues(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        item(key = NoteFilterKey.ALL) {
            NoteFilterChip(stringResource(R.string.notes_all), state.isShowing(null), { onCategoryChange(null) })
        }
        item(key = NoteFilterKey.FAVORITES) {
            NoteFilterChip(
                stringResource(R.string.notes_favorites), state.showFavoritesOnly, onToggleFavorites, Icons.Default.Star
            )
        }
        items(items = state.categories, key = NoteFilterKey::of) { category ->
            NoteFilterChip(
                category, state.isShowing(category), { onCategoryChange(category) }, Icons.AutoMirrored.Filled.Label
            )
        }
        // Without this chip, the notes without a category can only be reached through "All".
        if (counts.uncategorized > 0) {
            item(key = NoteFilterKey.UNCATEGORIZED) {
                NoteFilterChip(
                    stringResource(R.string.notes_uncategorized), state.isShowing(""), { onCategoryChange("") },
                    Icons.AutoMirrored.Filled.LabelOff
                )
            }
        }
    }
}

@Composable
private fun NoteFilterChip(text: String, selected: Boolean, onClick: () -> Unit, icon: ImageVector? = null) {
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = { Text(text) },
        leadingIcon = icon?.let {
            { Icon(imageVector = it, contentDescription = null, modifier = Modifier.size(18.dp)) }
        }
    )
}
