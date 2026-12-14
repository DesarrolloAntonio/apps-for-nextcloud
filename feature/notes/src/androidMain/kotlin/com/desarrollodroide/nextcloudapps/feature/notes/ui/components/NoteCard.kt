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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.desarrollodroide.nextcloudapps.feature.ui.components.AppDropdownMenu
import com.desarrollodroide.nextcloudapps.feature.ui.components.AppDropdownMenuDivider
import com.desarrollodroide.nextcloudapps.feature.ui.components.AppDropdownMenuItem
import com.desarrollodroide.nextcloudapps.feature.ui.components.AppMenuAccent
import com.desarrollodroide.nextcloudapps.model.notes.Note
import kotlinx.datetime.Instant
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import kotlin.time.ExperimentalTime

@Composable
fun NoteCard(
    note: Note,
    isSelected: Boolean = false,
    /**
     * The note has an unresolved 412.
     *
     * It used to be flagged ONLY with the badge in the top bar ("there are 2 conflicts"), so the stuck
     * note looked the same as the healthy ones and you had to open the tray to know which one it was.
     * The list is where you look for it.
     */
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
        // 28dp, like the rest of the redesign's cards. With 16 the note
        // looked like it came from a different app than the Deck card or the bookmark one.
        shape = RoundedCornerShape(28.dp),
        colors = CardDefaults.cardColors(
            // surfaceContainer (one tint step above surface) so the card reads
            // as a distinct block against the gradient background. Was surface,
            // which blended into the page.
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
                // At the top, not centered: with a two-line title the star went to the middle
                // of the text block instead of staying level with the first line.
                verticalAlignment = Alignment.Top
            ) {
                // Two lines, not one: in a note the title IS the content ("Trucks with
                // little space" used to end up as "Trucks with little…") and cutting it mid-word
                // forces you to open it to know which one it is.
                Text(
                    text = note.title.ifBlank { "Untitled" },
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .weight(1f)
                        .padding(top = 4.dp)
                )

                Row(verticalAlignment = Alignment.CenterVertically) {
                    // 38 dp is below the Material 3 minimum touch target
                    // (48 dp). On the phone the IconButton's minimum padding
                    // hid it; on the tablet the accessibility check caught it: targets of 38×48 dp.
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
                                "Remove from favorites"
                            } else {
                                "Add to favorites"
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
                                contentDescription = "More options",
                                modifier = Modifier.size(20.dp)
                            )
                        }

                        AppDropdownMenu(
                            expanded = showMenu,
                            onDismissRequest = { showMenu = false }
                        ) {
                            AppDropdownMenuItem(
                                text = "Edit",
                                icon = Icons.Default.Edit,
                                accent = AppMenuAccent.Green,
                                onClick = {
                                    showMenu = false
                                    onEditClick()
                                }
                            )
                            // Without write permission the server rejects both, and
                            // "Delete" also hid the note with a lying "Note deleted".
                            if (!note.readonly) {
                                AppDropdownMenuItem(
                                    text = "Change category",
                                    icon = Icons.AutoMirrored.Filled.Label,
                                    accent = AppMenuAccent.Blue,
                                    onClick = {
                                        showMenu = false
                                        onCategoryClick()
                                    }
                                )
                            }
                            AppDropdownMenuItem(
                                text = if (note.favorite) "Remove favorite" else "Add favorite",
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
                                    text = "Delete",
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
                // Outline and small corner, like the category in the design: a filled `SuggestionChip`
                // competed with the note text itself, and at 24dp tall it did not reach
                // the minimum touch target.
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
                            text = "Conflict",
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
                            contentDescription = "Not synchronized",
                            modifier = Modifier.size(15.dp),
                            tint = MaterialTheme.colorScheme.onTertiaryContainer,
                        )
                        Text(
                            text = "Pending",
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
                            text = "Read-only",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(start = 5.dp),
                        )
                    }
                }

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
                            .clickable(onClick = onCategoryClick)
                            .padding(horizontal = 13.dp, vertical = 5.dp)
                    )
                } else {
                    Spacer(modifier = Modifier.width(1.dp))
                }

                Text(
                    text = formatRelativeTime(note.modified),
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
 * It has to **collapse the whitespace**, which is what iOS does
 * (`NoteContentUtils.preview`). A note that starts with a blank line (`"1×30\n\n11×30,66"`, which
 * is normal in Markdown) left the second line of the preview empty, and with `maxLines = 2` the
 * overflow "…" fell **alone**, on its own line. On screen you saw the title, one
 * line of text and loose ellipsis dots below.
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
        // Tables: the separator row (|---|---|) says nothing, so it goes entirely; in the others the
        // pipes become spaces. Without this the summary came out as
        // "… | a | b | |---|---| | 1 | 2 | …", which is pure noise.
        .replace(Regex("^\\s*\\|?[\\s:|-]*-[\\s:|-]*\\|?\\s*$", RegexOption.MULTILINE), "")
        .replace(Regex("^\\s*\\|(.*)\\|\\s*$", RegexOption.MULTILINE), "$1")
        .replace('|', ' ')
        .replace(Regex("!?\\[([^]]*)]\\([^)]*\\)"), "$1")
        .replace(Regex("\\*\\*(.+?)\\*\\*"), "$1")
        .replace(Regex("\\*(.+?)\\*"), "$1")
        .replace(Regex("~~(.+?)~~"), "$1")
        .replace(Regex("`+([^`]*)`+"), "$1")
        // The underscore marks emphasis ONLY outside a word. The old rule was
        // `_{1,3}(.*?)_{1,3}` and ate the ones inside: `OFFLINE_EDIT_BACK` was drawn as
        // `OFFLINEEDITBACK`. CommonMark does not allow
        // intraword emphasis with `_` either, so this is also the correct behavior.
        .replace(Regex("(?<![\\p{L}\\p{N}_])__(.+?)__(?![\\p{L}\\p{N}_])"), "$1")
        .replace(Regex("(?<![\\p{L}\\p{N}_])_(.+?)_(?![\\p{L}\\p{N}_])"), "$1")
        .replace(Regex("\\s+"), " ")
        .trim()
}

/**
 * Formats a Unix timestamp (seconds) into a readable date string, e.g. "Feb 5, 2026".
 */
@OptIn(ExperimentalTime::class)
internal fun formatRelativeTime(epochSeconds: Long): String {
    if (epochSeconds <= 0) return ""
    return try {
        // kotlinx-datetime handles leap years and real month lengths. The previous manual
        // math (365.25-day years + fixed 28-day February) drifted and could emit wrong dates.
        val localDateTime = Instant.fromEpochSeconds(epochSeconds)
            .toLocalDateTime(TimeZone.currentSystemDefault())
        val months = arrayOf(
            "Jan", "Feb", "Mar", "Apr", "May", "Jun",
            "Jul", "Aug", "Sep", "Oct", "Nov", "Dec"
        )
        val month = months[localDateTime.monthNumber - 1]
        "$month ${localDateTime.dayOfMonth}, ${localDateTime.year}"
    } catch (e: Exception) {
        ""
    }
}
