package com.desarrollodroide.nextcloudapps.feature.notes.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Label
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material.icons.filled.SyncProblem
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.desarrollodroide.nextcloudapps.feature.notes.utils.stripMarkdown
import com.desarrollodroide.nextcloudapps.feature.ui.components.AppDropdownMenu
import com.desarrollodroide.nextcloudapps.feature.ui.components.AppDropdownMenuDivider
import com.desarrollodroide.nextcloudapps.feature.ui.components.AppDropdownMenuItem
import com.desarrollodroide.nextcloudapps.feature.ui.components.AppMenuAccent
import com.desarrollodroide.nextcloudapps.feature.ui.components.localized
import com.desarrollodroide.nextcloudapps.feature.ui.theme.AppTheme
import com.desarrollodroide.nextcloudapps.feature.ui.theme.ThemePreviews
import com.desarrollodroide.nextcloudapps.model.notes.Note
import com.desarrollodroide.nextcloudapps.notes.R
import com.desarrollodroide.nextcloudapps.ui.R as UiR
import kotlin.time.ExperimentalTime
import kotlin.time.Instant
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime

@Composable
fun NoteCard(
    note: Note,
    /** The note has an unresolved 412. The badge of the top bar only says how many there are, not which ones. */
    hasConflict: Boolean = false,
    /** Not uploaded to the server yet. The same mark as the Deck boards. */
    hasPendingSync: Boolean = false,
    onClick: () -> Unit,
    onFavoriteClick: () -> Unit,
    onEditClick: () -> Unit,
    onDeleteClick: () -> Unit,
    onCategoryClick: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        // 28dp, like the Deck and the bookmark cards.
        shape = RoundedCornerShape(28.dp),
        // One tint step above `surface`, which would blend into the gradient background.
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                // At the top, not centered: with a two-line title the star would go to the middle of the text block.
                verticalAlignment = Alignment.Top
            ) {
                // Two lines, not one: in a note the title IS the content, and cutting it forces you to open the note
                // to know which one it is.
                Text(
                    text = note.title.ifBlank { stringResource(R.string.notes_untitled) },
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .weight(1f)
                        .padding(top = 4.dp)
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    StarButton(note.favorite, onFavoriteClick)
                    NoteMenu(note, onEditClick, onCategoryClick, onFavoriteClick, onDeleteClick)
                }
            }
            NoteSummary(note.content)
            Spacer(modifier = Modifier.height(12.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                NoteMarks(hasConflict, hasPendingSync, note.readonly)
                if (note.category.isNotBlank()) {
                    CategoryLabel(
                        note.category, enabled = !note.readonly, onCategoryClick, Modifier.weight(1f, fill = false)
                    )
                } else {
                    Spacer(modifier = Modifier.width(1.dp))
                }
                Text(
                    text = formatNoteDate(note.modified),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 8.dp)
                )
            }
        }
    }
}

@Composable
private fun StarButton(isFavorite: Boolean, onClick: () -> Unit) {
    // 48 dp is the Material 3 minimum touch target.
    IconButton(onClick = onClick, modifier = Modifier.size(48.dp)) {
        Icon(
            imageVector = if (isFavorite) Icons.Default.Star else Icons.Outlined.StarBorder,
            contentDescription = stringResource(
                if (isFavorite) R.string.notes_remove_from_favorites else R.string.notes_add_to_favorites
            ),
            tint = if (isFavorite) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(20.dp)
        )
    }
}

/** The ⋮ and what it opens. */
@Composable
private fun NoteMenu(
    note: Note,
    onEditClick: () -> Unit,
    onCategoryClick: () -> Unit,
    onFavoriteClick: () -> Unit,
    onDeleteClick: () -> Unit
) {
    var isOpen by remember { mutableStateOf(false) }
    val closingAfter = { action: () -> Unit ->
        {
            isOpen = false
            action()
        }
    }
    Box {
        IconButton(onClick = { isOpen = true }, modifier = Modifier.size(48.dp)) {
            Icon(
                imageVector = Icons.Default.MoreVert,
                contentDescription = stringResource(UiR.string.common_more_options),
                modifier = Modifier.size(20.dp)
            )
        }
        AppDropdownMenu(expanded = isOpen, onDismissRequest = { isOpen = false }) {
            AppDropdownMenuItem(
                text = stringResource(UiR.string.common_edit),
                icon = Icons.Default.Edit,
                accent = AppMenuAccent.Green,
                onClick = closingAfter(onEditClick)
            )
            // Without write permission the server rejects both, and deleting would hide the note and say "Note deleted"
            // anyway.
            if (!note.readonly) {
                AppDropdownMenuItem(
                    text = stringResource(R.string.notes_change_category),
                    icon = Icons.AutoMirrored.Filled.Label,
                    accent = AppMenuAccent.Blue,
                    onClick = closingAfter(onCategoryClick)
                )
            }
            AppDropdownMenuItem(
                text = stringResource(
                    if (note.favorite) R.string.notes_remove_favorite else R.string.notes_add_favorite
                ),
                icon = if (note.favorite) Icons.Default.StarBorder else Icons.Default.Star,
                accent = AppMenuAccent.Orange,
                onClick = closingAfter(onFavoriteClick)
            )
            if (!note.readonly) {
                AppDropdownMenuDivider()
                AppDropdownMenuItem(
                    text = stringResource(UiR.string.common_delete),
                    icon = Icons.Default.Delete,
                    isDestructive = true,
                    onClick = closingAfter(onDeleteClick)
                )
            }
        }
    }
}

/** The beginning of the text, on two lines. A note without text does not leave the room for it. */
@Composable
private fun NoteSummary(content: String) {
    val summary = remember(content) { stripMarkdown(content).take(160) }
    if (summary.isBlank()) return
    Spacer(modifier = Modifier.height(8.dp))
    Text(
        text = summary,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis
    )
}

/** What there is to know about the note before touching it. */
@Composable
private fun NoteMarks(hasConflict: Boolean, hasPendingSync: Boolean, isReadOnly: Boolean) {
    val colors = MaterialTheme.colorScheme
    if (hasConflict) {
        NoteMark(
            stringResource(R.string.notes_conflict), Icons.Default.SyncProblem,
            colors.errorContainer, colors.onErrorContainer
        )
    }
    if (hasPendingSync) {
        NoteMark(
            stringResource(UiR.string.common_pending), Icons.Default.CloudOff,
            colors.tertiaryContainer, colors.onTertiaryContainer,
            iconDescription = stringResource(UiR.string.common_not_synchronized)
        )
    }
    if (isReadOnly) {
        NoteMark(
            stringResource(R.string.notes_read_only), Icons.Default.Lock,
            colors.surfaceVariant, colors.onSurfaceVariant
        )
    }
}

@Composable
private fun NoteMark(
    text: String,
    icon: ImageVector,
    containerColor: Color,
    contentColor: Color,
    iconDescription: String? = null
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .padding(end = 8.dp)
            .clip(RoundedCornerShape(50))
            .background(containerColor)
            .padding(horizontal = 10.dp, vertical = 4.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = iconDescription,
            modifier = Modifier.size(15.dp),
            tint = contentColor
        )
        Text(
            text = text,
            style = MaterialTheme.typography.labelMedium,
            color = contentColor,
            modifier = Modifier.padding(start = 5.dp)
        )
    }
}

/** An outline and not a filled chip, which would compete with the text of the note. */
@Composable
private fun CategoryLabel(category: String, enabled: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Text(
        text = category,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .border(
                width = 1.dp,
                color = MaterialTheme.colorScheme.outlineVariant,
                shape = RoundedCornerShape(8.dp)
            )
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 13.dp, vertical = 5.dp)
    )
}

/** Epoch seconds as "Feb 5, 2026", in the device's time zone. Empty for a note that has no date yet. */
@OptIn(ExperimentalTime::class)
internal fun formatNoteDate(epochSeconds: Long): String {
    if (epochSeconds <= 0) return ""
    val date = Instant.fromEpochSeconds(epochSeconds).toLocalDateTime(TimeZone.currentSystemDefault())
    return date.date.localized()
}

// region Previews

@Composable
private fun CardPreview(note: Note, hasConflict: Boolean = false, hasPendingSync: Boolean = false) {
    AppTheme {
        Box(modifier = Modifier.padding(16.dp)) {
            NoteCard(
                note = note,
                hasConflict = hasConflict,
                hasPendingSync = hasPendingSync,
                onClick = {},
                onFavoriteClick = {},
                onEditClick = {},
                onDeleteClick = {},
                onCategoryClick = {}
            )
        }
    }
}

@ThemePreviews
@Composable
private fun NoteCardPreview() = CardPreview(
    Note(
        id = 1,
        title = "Monday Meeting",
        content = "Review the backlog and close the release.",
        category = "Work",
        favorite = true,
        modified = 1_756_000_000L
    )
)

@ThemePreviews
@Composable
private fun NoteCardLongPreview() = CardPreview(
    Note(
        id = 2,
        title = "A note with an absurdly long title that should overflow and show ellipses",
        content = "### Markdown Header\n\nWith *emphasis*, **bold** and a [url](https://nextcloud.com). " +
            "It should look clean here.\n\nSecond line that should also appear if there is room for it.",
        category = "Personal / Projects / Android",
        favorite = false,
        modified = 1_755_900_000L
    )
)

/** All that can be wrong with a note at once: the category gives way. */
@ThemePreviews
@Composable
private fun NoteCardMarksPreview() = CardPreview(
    Note(
        id = 3,
        title = "Shared with me",
        content = "",
        category = "Work",
        modified = 1_755_900_000L,
        readonly = true
    ),
    hasConflict = true,
    hasPendingSync = true
)

// endregion
