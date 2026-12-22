package com.desarrollodroide.nextcloudapps.feature.notes.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material.icons.automirrored.filled.Label
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.desarrollodroide.nextcloudapps.feature.ui.components.AppDropdownMenu
import com.desarrollodroide.nextcloudapps.feature.ui.components.AppDropdownMenuDivider
import com.desarrollodroide.nextcloudapps.feature.ui.components.AppDropdownMenuItem
import com.desarrollodroide.nextcloudapps.feature.ui.components.AppMenuAccent
import com.desarrollodroide.nextcloudapps.feature.ui.components.format
import com.desarrollodroide.nextcloudapps.model.notes.Note
import com.desarrollodroide.nextcloudapps.notes.R
import com.desarrollodroide.nextcloudapps.ui.R as UiR
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import kotlin.time.ExperimentalTime
import kotlin.time.Instant

@Composable
fun NoteCard(
    note: Note,
    isSelected: Boolean = false,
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
    var showMenu by remember { mutableStateOf(false) }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        // 28dp, like the Deck and the bookmark cards.
        shape = RoundedCornerShape(28.dp),
        colors = CardDefaults.cardColors(
            // One tint step above `surface`, which would blend into the gradient background.
            containerColor = if (isSelected)
                MaterialTheme.colorScheme.primaryContainer
            else
                MaterialTheme.colorScheme.surfaceContainer
        ),
        elevation = CardDefaults.cardElevation(
            defaultElevation = 0.dp
        )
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
                    // 48 dp is the Material 3 minimum touch target.
                    IconButton(
                        onClick = onFavoriteClick,
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(
                            imageVector = if (note.favorite) {
                                Icons.Default.Star
                            } else {
                                Icons.Outlined.StarBorder
                            },
                            contentDescription = if (note.favorite) {
                                stringResource(R.string.notes_remove_from_favorites)
                            } else {
                                stringResource(R.string.notes_add_to_favorites)
                            },
                            tint = if (note.favorite) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            modifier = Modifier.size(20.dp)
                        )
                    }

                    Box {
                        IconButton(
                            onClick = { showMenu = true },
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.MoreVert,
                                contentDescription = stringResource(UiR.string.common_more_options),
                                modifier = Modifier.size(20.dp)
                            )
                        }

                        AppDropdownMenu(
                            expanded = showMenu,
                            onDismissRequest = { showMenu = false }
                        ) {
                            AppDropdownMenuItem(
                                text = stringResource(UiR.string.common_edit),
                                icon = Icons.Default.Edit,
                                accent = AppMenuAccent.Green,
                                onClick = {
                                    showMenu = false
                                    onEditClick()
                                }
                            )
                            // Without write permission the server rejects both, and deleting would hide the note and
                            // say "Note deleted" anyway.
                            if (!note.readonly) {
                                AppDropdownMenuItem(
                                    text = stringResource(R.string.notes_change_category),
                                    icon = Icons.AutoMirrored.Filled.Label,
                                    accent = AppMenuAccent.Blue,
                                    onClick = {
                                        showMenu = false
                                        onCategoryClick()
                                    }
                                )
                            }
                            AppDropdownMenuItem(
                                text = stringResource(
                                    if (note.favorite) R.string.notes_remove_favorite else R.string.notes_add_favorite
                                ),
                                icon = if (note.favorite) {
                                    Icons.Default.StarBorder
                                } else {
                                    Icons.Default.Star
                                },
                                accent = AppMenuAccent.Orange,
                                onClick = {
                                    showMenu = false
                                    onFavoriteClick()
                                }
                            )
                            if (!note.readonly) {
                                AppDropdownMenuDivider()
                                AppDropdownMenuItem(
                                    text = stringResource(UiR.string.common_delete),
                                    icon = Icons.Default.Delete,
                                    isDestructive = true,
                                    onClick = {
                                        showMenu = false
                                        onDeleteClick()
                                    }
                                )
                            }
                        }
                    }
                }
            }

            // Content preview
            val preview = stripMarkdown(note.content).take(160)
            if (preview.isNotBlank()) {
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = preview,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Bottom row: category + date
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (hasConflict) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .padding(end = 8.dp)
                            .clip(RoundedCornerShape(50))
                            .background(MaterialTheme.colorScheme.errorContainer)
                            .padding(horizontal = 10.dp, vertical = 4.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Default.SyncProblem,
                            contentDescription = null,
                            modifier = Modifier.size(15.dp),
                            tint = MaterialTheme.colorScheme.onErrorContainer,
                        )
                        Text(
                            text = stringResource(R.string.notes_conflict),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.padding(start = 5.dp),
                        )
                    }
                }

                if (hasPendingSync) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .padding(end = 8.dp)
                            .clip(RoundedCornerShape(50))
                            .background(MaterialTheme.colorScheme.tertiaryContainer)
                            .padding(horizontal = 10.dp, vertical = 4.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Default.CloudOff,
                            contentDescription = stringResource(UiR.string.common_not_synchronized),
                            modifier = Modifier.size(15.dp),
                            tint = MaterialTheme.colorScheme.onTertiaryContainer,
                        )
                        Text(
                            text = stringResource(UiR.string.common_pending),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onTertiaryContainer,
                            modifier = Modifier.padding(start = 5.dp),
                        )
                    }
                }

                if (note.readonly) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .padding(end = 8.dp)
                            .clip(RoundedCornerShape(50))
                            .background(MaterialTheme.colorScheme.surfaceVariant)
                            .padding(horizontal = 10.dp, vertical = 4.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Default.Lock,
                            contentDescription = null,
                            modifier = Modifier.size(15.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            text = stringResource(R.string.notes_read_only),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(start = 5.dp),
                        )
                    }
                }

                // An outline and not a filled chip, which would compete with the text of the note.
                if (note.category.isNotBlank()) {
                    Text(
                        text = note.category,
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .weight(1f, fill = false)
                            .clip(RoundedCornerShape(8.dp))
                            .border(
                                width = 1.dp,
                                color = MaterialTheme.colorScheme.outlineVariant,
                                shape = RoundedCornerShape(8.dp)
                            )
                            .clickable(enabled = !note.readonly, onClick = onCategoryClick)
                            .padding(horizontal = 13.dp, vertical = 5.dp)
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

@Preview(showBackground = true)
@Composable
fun NoteCardPreview() {
    MaterialTheme {
        Box(modifier = Modifier.padding(16.dp)) {
            NoteCard(
                note = Note(
                    id = 1,
                    title = "Monday Meeting",
                    content = "Review the backlog and close the release.",
                    category = "Work",
                    favorite = true,
                    modified = 1_756_000_000L
                ),
                onClick = {},
                onFavoriteClick = {},
                onEditClick = {},
                onDeleteClick = {},
                onCategoryClick = {}
            )
        }
    }
}

@Preview(showBackground = true)
@Composable
fun NoteCardLongPreview() {
    MaterialTheme {
        Box(modifier = Modifier.padding(16.dp)) {
            NoteCard(
                note = Note(
                    id = 2,
                    title = "A note with an absurdly long title that should overflow and show ellipses",
                    content = "### Markdown Header\n\nThis is content with *emphasis*, **bold** and a [url](https://nextcloud.com). It should look clean in the preview.\n\nSecond line that should also appear if the preview holds up to 2 lines.",
                    category = "Personal / Projects / Android",
                    favorite = false,
                    modified = 1_755_900_000L
                ),
                onClick = {},
                onFavoriteClick = {},
                onEditClick = {},
                onDeleteClick = {},
                onCategoryClick = {}
            )
        }
    }
}

/**
 * Strips common markdown characters for a plain-text preview.
 *
 * It has to **collapse the whitespace**, like iOS (`NoteContentUtils.preview`). A blank line, which is normal in
 * Markdown (`"1×30\n\n11×30,66"`), would be the second and last line of the preview, with only the overflow "…" in
 * it.
 */
internal fun stripMarkdown(content: String): String {
    return content
        // Code blocks: the fences go, the code stays.
        .replace(Regex("^```.*$", RegexOption.MULTILINE), "")
        .replace(Regex("^#{1,6}\\s+", RegexOption.MULTILINE), "")
        // Task checkboxes BEFORE the bullets, or a loose "[ ]" is left in the summary.
        .replace(Regex("^\\s*[-*+]\\s+\\[[ xX]]\\s*", RegexOption.MULTILINE), "")
        .replace(Regex("^\\s*[-*+]\\s+", RegexOption.MULTILINE), "")
        .replace(Regex("^\\s*\\d+\\.\\s+", RegexOption.MULTILINE), "")
        .replace(Regex("^\\s*>\\s?", RegexOption.MULTILINE), "")
        // Tables: the separator row (|---|---|) says nothing, so it goes entirely; in the others the pipes become
        // spaces.
        .replace(Regex("^\\s*\\|?[\\s:|-]*-[\\s:|-]*\\|?\\s*$", RegexOption.MULTILINE), "")
        .replace(Regex("^\\s*\\|(.*)\\|\\s*$", RegexOption.MULTILINE), "$1")
        .replace('|', ' ')
        .replace(Regex("!?\\[([^]]*)]\\([^)]*\\)"), "$1")
        .replace(Regex("\\*\\*(.+?)\\*\\*"), "$1")
        .replace(Regex("\\*(.+?)\\*"), "$1")
        .replace(Regex("~~(.+?)~~"), "$1")
        .replace(Regex("`+([^`]*)`+"), "$1")
        // The underscore marks emphasis ONLY outside a word, as in CommonMark. Otherwise `OFFLINE_EDIT_BACK` would be
        // drawn as `OFFLINEEDITBACK`.
        .replace(Regex("(?<![\\p{L}\\p{N}_])__(.+?)__(?![\\p{L}\\p{N}_])"), "$1")
        .replace(Regex("(?<![\\p{L}\\p{N}_])_(.+?)_(?![\\p{L}\\p{N}_])"), "$1")
        .replace(Regex("\\s+"), " ")
        .trim()
}

/** Epoch seconds as "Feb 5, 2026", in the device's time zone. Empty for a note that has no date yet. */
@OptIn(ExperimentalTime::class)
internal fun formatNoteDate(epochSeconds: Long): String {
    if (epochSeconds <= 0) return ""
    val date = Instant.fromEpochSeconds(epochSeconds).toLocalDateTime(TimeZone.currentSystemDefault())
    return date.date.format("MMM d, yyyy")
}
