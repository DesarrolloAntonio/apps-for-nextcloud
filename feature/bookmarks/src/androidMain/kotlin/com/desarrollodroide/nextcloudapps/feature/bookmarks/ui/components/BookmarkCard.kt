package com.desarrollodroide.nextcloudapps.feature.bookmarks.ui.components

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.material3.MaterialTheme
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Row
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.automirrored.filled.DriveFileMove
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.desarrollodroide.nextcloudapps.feature.ui.components.AppDropdownMenu
import com.desarrollodroide.nextcloudapps.feature.bookmarks.ui.models.BookmarkAction
import com.desarrollodroide.nextcloudapps.model.bookmarks.Bookmark
import com.desarrollodroide.nextcloudapps.common.utils.countOf

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun BookmarkCard(
    bookmark: Bookmark,
    onClick: () -> Unit,
    onActionClick: (BookmarkAction) -> Unit,
    modifier: Modifier = Modifier,
    isSelected: Boolean = false,
    isBulkMode: Boolean = false,
    onLongClick: (() -> Unit)? = null,
    /** When true, the card belongs to the trash screen and its menu only exposes
     *  Restore / Delete permanently. */
    inTrash: Boolean = false,
    /**
     * Tapping a tag on the card opens that tag, like on the web.
     *
     * They used to be drawn as `AssistChip` with `onClick = { }`: with their ripple and all, inviting
     * a tap that did nothing. Without a callback they are drawn as plain text, no ripple, so they
     * promise nothing.
     */
    onTagClick: ((String) -> Unit)? = null,
    /** Not uploaded to the server yet. Notes already showed this; Bookmarks did not. */
    isPending: Boolean = false
) {
    var showMenu by remember { mutableStateOf(false) }

    Card(
        modifier = modifier
            .fillMaxWidth()
            // `bm_row_{id}` — the id, not the title: the title is typed by the user and can repeat
            // y cambia al editarlo.
            .testTag("bm_row_${bookmark.id}")
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick
            ),
        // 28dp, like the note and Deck cards. `shapes.medium` is 12 and left the bookmark with a
        // corner from another era compared to the rest of the app.
        shape = RoundedCornerShape(28.dp),
        colors = CardDefaults.cardColors(
            // surfaceContainer (one tint step above surface) so the card reads
            // as a distinct block against the gradient background. Was surface,
            // which blended in.
            containerColor = when {
                isSelected -> MaterialTheme.colorScheme.primaryContainer
                bookmark.archivedFile != null ->
                    MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f)
                else -> MaterialTheme.colorScheme.surfaceContainer
            }
        ),
        elevation = CardDefaults.cardElevation(
            defaultElevation = 0.dp
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                // End padding is smaller than start so the trailing ⋯ menu button (which
                // carries its own ~12dp touch-target padding) sits closer to the card
                // edge instead of looking adrift. Other text/content keep the 16dp inset.
                .padding(start = 16.dp, end = 4.dp, top = 16.dp, bottom = 16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                // Checkbox in bulk mode or favicon
                if (isBulkMode) {
                    Checkbox(
                        checked = isSelected,
                        onCheckedChange = { onClick() },
                        modifier = Modifier
                            .size(40.dp)
                            .testTag("bm_row_checkbox_${bookmark.id}")
                    )
                } else {
                    // A theme surface instead of primary at 10%: on `surfaceContainer` that wash of
                    // primary was barely distinguishable from the card background.
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.surfaceContainerHighest),
                        contentAlignment = Alignment.Center
                    ) {
                        BookmarkFavicon(bookmarkId = bookmark.id) {
                            Text(
                                text = getDomainFirstLetter(bookmark.url),
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.Bold,
                                fontSize = 17.sp
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.width(14.dp))

                // Title, URL and info
                Column(
                    modifier = Modifier.weight(1f)
                ) {
                    Text(
                        text = bookmark.title.ifEmpty { bookmark.url },
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        color = MaterialTheme.colorScheme.onSurface
                    )

                    Spacer(modifier = Modifier.height(4.dp))

                    // Domain + inline indicators
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = getDomainFromUrl(bookmark.url),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )

                        if (bookmark.clickcount > 0) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.TouchApp,
                                    contentDescription = null,
                                    modifier = Modifier.size(14.dp),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
                                )
                                Text(
                                    text = "${bookmark.clickcount}",
                                    fontSize = 12.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
                                )
                            }
                        }

                        if (isPending) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(50))
                                    .background(MaterialTheme.colorScheme.tertiaryContainer)
                                    .padding(horizontal = 8.dp, vertical = 2.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.CloudOff,
                                    contentDescription = "Not synchronized",
                                    modifier = Modifier.size(12.dp),
                                    tint = MaterialTheme.colorScheme.onTertiaryContainer
                                )
                                Text(
                                    text = "Pending",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onTertiaryContainer,
                                    modifier = Modifier.padding(start = 4.dp)
                                )
                            }
                        }

                        if (!bookmark.available) {
                            Icon(
                                imageVector = Icons.Default.LinkOff,
                                contentDescription = "Unavailable",
                                modifier = Modifier.size(14.dp),
                                tint = MaterialTheme.colorScheme.error
                            )
                        }

                        if (bookmark.archivedFile != null) {
                            Icon(
                                imageVector = Icons.Default.Archive,
                                contentDescription = "Archived",
                                modifier = Modifier.size(14.dp),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
                            )
                        }

                        if (bookmark.folders.size > 1) {
                            Icon(
                                imageVector = Icons.Default.FolderCopy,
                                contentDescription = "In " + countOf(bookmark.folders.size, "folder"),
                                modifier = Modifier.size(14.dp),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
                            )
                        }
                    }

                    if (bookmark.description.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = bookmark.description,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                // Menu button (hidden in bulk mode)
                if (!isBulkMode) {
                    Box {
                        IconButton(
                            onClick = { showMenu = true },
                            modifier = Modifier.testTag("bm_row_menu_${bookmark.id}")
                        ) {
                            Icon(
                                imageVector = Icons.Default.MoreVert,
                                contentDescription = "More options",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        AppDropdownMenu(
                            expanded = showMenu,
                            onDismissRequest = { showMenu = false }
                        ) {
                            BookmarkActionsMenuItems(
                                bookmark = bookmark,
                                inTrash = inTrash,
                                onActionClick = onActionClick,
                                onDismiss = { showMenu = false }
                            )
                        }
                    }
                }
            }

            // Tags
            if (bookmark.tags.isNotEmpty()) {
                // In selection mode the WHOLE card is a selection target: a tag that took the tap
                // would change the filter with bookmarks already selected and leave the selection
                // out of sync. Without a callback the chip is text and the tap falls on the card,
                // which is what the user wants there.
                val effectiveOnTagClick = if (isBulkMode) null else onTagClick
                Spacer(modifier = Modifier.height(12.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    bookmark.tags.take(3).forEach { tag ->
                        TagChip(
                            text = tag,
                            containerColor = MaterialTheme.colorScheme.secondaryContainer,
                            labelColor = MaterialTheme.colorScheme.onSecondaryContainer,
                            onClick = effectiveOnTagClick?.let { { it(tag) } }
                        )
                    }
                    if (bookmark.tags.size > 3) {
                        // "+N" does not filter by anything in particular: it is a count, not a control.
                        TagChip(
                            text = "+${bookmark.tags.size - 3}",
                            containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                            labelColor = MaterialTheme.colorScheme.onSurfaceVariant,
                            onClick = null
                        )
                    }
                }
            }

        }
    }
}

private fun getDomainFromUrl(url: String): String {
    return try {
        val cleanUrl = url.removePrefix("http://").removePrefix("https://").removePrefix("www.")
        cleanUrl.substringBefore("/")
    } catch (e: Exception) {
        url
    }
}

private fun getDomainFirstLetter(url: String): String {
    val domain = getDomainFromUrl(url)
    return domain.firstOrNull()?.uppercase() ?: "B"
}

private val previewBookmark = Bookmark(
    id = 1,
    url = "https://docs.nextcloud.com/server/latest/admin_manual/configuration_server/occ_command.html",
    title = "Using the occ command",
    description = "The occ command manual, which is where half of Nextcloud gets fixed.",
    added = 1_756_000_000L,
    tags = listOf("nextcloud", "admin", "cli")
)

/**
 * A card tag. With [onClick] it behaves like a chip; without it, it is just text with a background
 * (no ripple, no button role for TalkBack).
 */
@Composable
private fun TagChip(
    text: String,
    containerColor: Color,
    labelColor: Color,
    onClick: (() -> Unit)?
) {
    val base = Modifier
        .height(28.dp)
        .clip(RoundedCornerShape(8.dp))
        .background(containerColor)
    Box(
        modifier = if (onClick != null) base.clickable(onClick = onClick) else base,
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            fontSize = 12.sp,
            color = labelColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 12.dp)
        )
    }
}

@Preview
@Composable
fun BookmarkCardPreview() {
    MaterialTheme {
        BookmarkCard(bookmark = previewBookmark, onClick = {}, onActionClick = {})
    }
}

// No title and no description: the card has to cope with the URL alone without leaving gaps.
@Preview
@Composable
fun BookmarkCardBarePreview() {
    MaterialTheme {
        BookmarkCard(
            bookmark = previewBookmark.copy(title = "", description = "", tags = emptyList()),
            onClick = {},
            onActionClick = {}
        )
    }
}

// Multi-selection mode, selected.
@Preview
@Composable
fun BookmarkCardSelectedPreview() {
    MaterialTheme {
        BookmarkCard(
            bookmark = previewBookmark,
            onClick = {},
            onActionClick = {},
            isSelected = true,
            isBulkMode = true
        )
    }
}

// In the trash the menu only offers Restore / Delete permanently.
@Preview
@Composable
fun BookmarkCardInTrashPreview() {
    MaterialTheme {
        BookmarkCard(bookmark = previewBookmark, onClick = {}, onActionClick = {}, inTrash = true)
    }
}
