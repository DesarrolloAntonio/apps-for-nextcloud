package com.desarrollodroide.nextcloudapps.feature.bookmarks.ui.components

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.material3.MaterialTheme
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.automirrored.filled.DriveFileMove
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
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
    inTrash: Boolean = false
) {
    var showMenu by remember { mutableStateOf(false) }

    Card(
        modifier = modifier
            .fillMaxWidth()
            // `bm_row_{id}` — el id, no el titulo: el titulo lo escribe el usuario, puede repetirse
            // y cambia al editarlo. Ver docs/testplans/BOOKMARKS.md §Fase 0.
            .testTag("bm_row_${bookmark.id}")
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick
            ),
        shape = MaterialTheme.shapes.medium,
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
                .padding(start = 16.dp, end = 4.dp, top = 12.dp, bottom = 12.dp)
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
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.1f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = getDomainFirstLetter(bookmark.url),
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.Bold,
                            fontSize = 18.sp
                        )
                    }
                }

                Spacer(modifier = Modifier.width(12.dp))

                // Title, URL and info
                Column(
                    modifier = Modifier.weight(1f)
                ) {
                    Text(
                        text = bookmark.title.ifEmpty { bookmark.url },
                        fontWeight = FontWeight.Medium,
                        fontSize = 16.sp,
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
                            fontSize = 13.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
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
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = bookmark.description,
                            fontSize = 14.sp,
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
                Spacer(modifier = Modifier.height(12.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    bookmark.tags.take(3).forEach { tag ->
                        AssistChip(
                            onClick = { },
                            label = {
                                Text(
                                    text = tag,
                                    fontSize = 12.sp
                                )
                            },
                            modifier = Modifier.height(28.dp),
                            colors = AssistChipDefaults.assistChipColors(
                                containerColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.1f),
                                labelColor = MaterialTheme.colorScheme.primary
                            ),
                            border = null
                        )
                    }
                    if (bookmark.tags.size > 3) {
                        AssistChip(
                            onClick = { },
                            label = {
                                Text(
                                    text = "+${bookmark.tags.size - 3}",
                                    fontSize = 12.sp
                                )
                            },
                            modifier = Modifier.height(28.dp),
                            colors = AssistChipDefaults.assistChipColors(
                                containerColor = MaterialTheme.colorScheme.surfaceVariant,
                                labelColor = MaterialTheme.colorScheme.onSurfaceVariant
                            ),
                            border = null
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
    description = "El manual del comando occ, que es por donde se arregla medio Nextcloud.",
    added = 1_756_000_000L,
    tags = listOf("nextcloud", "admin", "cli")
)

@Preview
@Composable
fun BookmarkCardPreview() {
    MaterialTheme {
        BookmarkCard(bookmark = previewBookmark, onClick = {}, onActionClick = {})
    }
}

// Sin título y sin descripción: la tarjeta tiene que aguantar la URL sola sin dejar huecos.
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

// Modo selección múltiple, marcada.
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

// En la papelera el menú sólo ofrece Restaurar / Borrar del todo.
@Preview
@Composable
fun BookmarkCardInTrashPreview() {
    MaterialTheme {
        BookmarkCard(bookmark = previewBookmark, onClick = {}, onActionClick = {}, inTrash = true)
    }
}
