package com.desarrollodroide.nextcloudapps.feature.notes.ui.adaptive

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.LabelOff
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material3.*
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.desarrollodroide.nextcloudapps.feature.ui.components.AppCreateFab
import com.desarrollodroide.nextcloudapps.feature.ui.components.BackdropBlurTopBar
import com.desarrollodroide.nextcloudapps.feature.ui.components.ListGroupPosition
import com.desarrollodroide.nextcloudapps.feature.ui.components.backdropBlurSource
import com.desarrollodroide.nextcloudapps.feature.ui.components.connectedListItemShape
import com.desarrollodroide.nextcloudapps.feature.ui.components.rememberBackdropBlurState
import com.desarrollodroide.nextcloudapps.model.notes.Note

/**
 * Sidebar pane for the notes adaptive layout.
 * Follows the same visual pattern as BookmarksSidebarPaneContent and NewsFeedsPaneContent.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NotesSidebarPaneContent(
    categories: List<String>,
    selectedCategory: String?,
    showFavoritesOnly: Boolean,
    notes: List<Note>,
    isExpanded: Boolean,
    onAllNotesClick: () -> Unit,
    onFavoritesClick: () -> Unit,
    onCategoryClick: (String) -> Unit,
    onNewNote: () -> Unit,
    onBackClick: (() -> Unit)? = null,
    pendingSyncCount: Int = 0,
    conflictCount: Int = 0,
    onSyncClick: () -> Unit = {},
    onConflictsClick: () -> Unit = {},
    isRefreshing: Boolean = false,
    onRefresh: () -> Unit = {},
    // Non-null on phone only → renders a "switch to Compact style" button in the top bar.
    onToggleListStyle: (() -> Unit)? = null
) {
    val totalCount = notes.size
    val favoritesCount = notes.count { it.favorite }

    // En tablet los dos paneles están pegados y cada uno desenfoca SU propio contenido: la barra
    // de la izquierda salía de un tono distinto que la de la derecha y el corte entre las dos era
    // una línea vertical recta a media cabecera. Aquí el desenfoque además no aporta —la barra
    // lateral apenas tiene contenido que pasar por debajo—, así que en expanded se apaga y las dos
    // cabeceras quedan del mismo color.
    val backdropBlur = rememberBackdropBlurState(enabled = !isExpanded)

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background
    ) {
        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = Color.Transparent,
            topBar = {
                BackdropBlurTopBar(state = backdropBlur) {
                TopAppBar(
                    title = {
                        Text(
                            text = "Notes",
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                    },
                    navigationIcon = {
                        if (onBackClick != null) {
                            FilledIconButton(
                                onClick = onBackClick,
                                colors = IconButtonDefaults.filledIconButtonColors(
                                    containerColor = MaterialTheme.colorScheme.surfaceVariant,
                                    contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                                    contentDescription = "Back"
                                )
                            }
                        }
                    },
                    actions = {
                        // List-style toggle (Sidebar → Compact). Phone only — the parent
                        // passes null on tablet, where the 3-pane layout always wins.
                        onToggleListStyle?.let { toggle ->
                            FilledIconButton(
                                onClick = toggle,
                                colors = IconButtonDefaults.filledIconButtonColors(
                                    containerColor = MaterialTheme.colorScheme.surfaceVariant,
                                    contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            ) {
                                Icon(
                                    imageVector = Icons.Default.ViewAgenda,
                                    contentDescription = "Switch to compact view"
                                )
                            }
                        }

                        // Offline-first: global sync/conflict indicators live on the home/sidebar
                        // (always visible on tablet, uncrowded), not buried in a category's list.
                        if (pendingSyncCount > 0) {
                            BadgedBox(badge = { Badge { Text(pendingSyncCount.toString()) } }) {
                                FilledIconButton(
                                    onClick = onSyncClick,
                                    colors = IconButtonDefaults.filledIconButtonColors(
                                        containerColor = MaterialTheme.colorScheme.surfaceVariant,
                                        contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Sync,
                                        contentDescription = "Sync pending changes"
                                    )
                                }
                            }
                        }
                        if (conflictCount > 0) {
                            BadgedBox(badge = { Badge { Text(conflictCount.toString()) } }) {
                                FilledIconButton(
                                    onClick = onConflictsClick,
                                    colors = IconButtonDefaults.filledIconButtonColors(
                                        containerColor = MaterialTheme.colorScheme.surfaceVariant,
                                        contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Warning,
                                        contentDescription = "Sync conflicts"
                                    )
                                }
                            }
                        }
                        // AND-51: la barra lateral se queda sin acción de crear a propósito.
                        // Una categoría de Notes no es un objeto que se cree: nace al asignarle un
                        // nombre a una nota (ver `CategoryDialog`), y la lista de aquí se deriva de
                        // las notas — una categoría vacía ni siquiera es representable. Así que no
                        // hay nada que crear desde este panel. (En Bookmarks sí: sus carpetas son
                        // objetos reales y pueden estar vacías, por eso su sidebar sí lleva '+'.)
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = Color.Transparent,
                        scrolledContainerColor = Color.Transparent
                    )
                )
                }
            },
            floatingActionButton = {
                if (!isExpanded) {
                    AppCreateFab(contentDescription = "New note", onClick = onNewNote)
                }
            }
        ) { paddingValues ->
            val topInset = paddingValues.calculateTopPadding()
            val pullToRefreshState = rememberPullToRefreshState()
            // The sidebar is the first screen (and the only one on a phone), so it
            // needs its own pull-to-refresh. Both panes share uiState.isRefreshing,
            // so gate the spinner on whether the pull started HERE — otherwise on
            // tablet it would jump to the content pane.
            var refreshStartedHere by remember { mutableStateOf(false) }
            LaunchedEffect(isRefreshing) { if (!isRefreshing) refreshStartedHere = false }
            PullToRefreshBox(
                isRefreshing = isRefreshing && refreshStartedHere,
                onRefresh = {
                    refreshStartedHere = true
                    onRefresh()
                },
                state = pullToRefreshState,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(top = if (backdropBlur.isSupported) 0.dp else topInset)
                    .backdropBlurSource(backdropBlur),
                indicator = {
                    PullToRefreshDefaults.Indicator(
                        state = pullToRefreshState,
                        isRefreshing = isRefreshing && refreshStartedHere,
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .padding(top = if (backdropBlur.isSupported) topInset else 0.dp)
                    )
                }
            ) {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(
                        start = 16.dp,
                        end = 16.dp,
                        top = if (backdropBlur.isSupported) topInset + 16.dp else 16.dp,
                        bottom = 16.dp
                    ),
                    // Tight spacing so connected-group cards visually touch.
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    // Quick Access section
                    item {
                        Text(
                            text = "Quick Access",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(top = 8.dp, bottom = 12.dp)
                        )
                    }

                    // All Notes
                    item {
                        SidebarFilterItem(
                            icon = Icons.Default.Notes,
                            title = "All Notes",
                            isSelected = selectedCategory == null && !showFavoritesOnly,
                            onClick = onAllNotesClick,
                            count = if (totalCount > 0) totalCount else null,
                            shape = connectedListItemShape(ListGroupPosition.Top)
                        )
                    }

                    // Favorites
                    item {
                        SidebarFilterItem(
                            icon = if (showFavoritesOnly) Icons.Default.Star
                            else Icons.Outlined.StarBorder,
                            title = "Favorites",
                            isSelected = showFavoritesOnly,
                            onClick = onFavoritesClick,
                            count = if (favoritesCount > 0) favoritesCount else null,
                            shape = connectedListItemShape(ListGroupPosition.Bottom)
                        )
                    }

                    // Categories section (+ an "Uncategorized" row when some notes
                    // have no category — otherwise those notes are only reachable
                    // through "All Notes").
                    val uncategorizedCount = notes.count { it.category.isBlank() }
                    val showUncategorized = uncategorizedCount > 0
                    // El guard era `categories.isNotEmpty()`, que se comía justo el caso que esta
                    // sección existe para cubrir: si NINGUNA nota tiene categoría, `categories` va
                    // vacía, y con ella se iba también la fila «Uncategorized» — las notas sin
                    // categoría quedaban accesibles sólo por «All Notes», que es literalmente lo que
                    // el comentario de arriba dice que no debe pasar.
                    //
                    // Lo delata el propio código de más abajo: `if (categories.isEmpty()) Single`
                    // dentro de un bloque que sólo corre cuando NO está vacía. Esa rama era
                    // inalcanzable, y es la forma que tenía que tener la fila cuando va sola.
                    if (categories.isNotEmpty() || showUncategorized) {
                        item {
                            Spacer(modifier = Modifier.height(16.dp))
                            Text(
                                text = "Categories",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.padding(top = 4.dp, bottom = 12.dp)
                            )
                        }

                        val rowCount = categories.size + if (showUncategorized) 1 else 0
                        itemsIndexed(categories, key = { _, c -> "category_$c" }) { index, category ->
                            val position = when {
                                rowCount == 1 -> ListGroupPosition.Single
                                index == 0 -> ListGroupPosition.Top
                                index == categories.lastIndex && !showUncategorized -> ListGroupPosition.Bottom
                                else -> ListGroupPosition.Middle
                            }
                            val categoryCount = notes.count { it.category == category }
                            SidebarFilterItem(
                                icon = Icons.Default.Label,
                                title = category,
                                isSelected = selectedCategory == category && !showFavoritesOnly,
                                onClick = { onCategoryClick(category) },
                                count = if (categoryCount > 0) categoryCount else null,
                                shape = connectedListItemShape(position)
                            )
                        }

                        if (showUncategorized) {
                            item(key = "category_uncategorized") {
                                SidebarFilterItem(
                                    icon = Icons.AutoMirrored.Filled.LabelOff,
                                    title = "Uncategorized",
                                    // "" is the uncategorized sentinel (null = all notes)
                                    isSelected = selectedCategory == "" && !showFavoritesOnly,
                                    onClick = { onCategoryClick("") },
                                    count = uncategorizedCount,
                                    shape = connectedListItemShape(
                                        if (categories.isEmpty()) ListGroupPosition.Single
                                        else ListGroupPosition.Bottom
                                    )
                                )
                            }
                        }
                    }

                    item {
                        Spacer(modifier = Modifier.height(32.dp))
                    }
                }

            }
        }
    }
}

// region Previews
private val previewNotes = listOf(
    Note(1, "Reunión del lunes", "Repasar el backlog", "Trabajo", true, 1_756_000_000L),
    Note(2, "Lista de la compra", "Pan, café, y fruta", "", false, 1_755_900_000L),
    Note(3, "Idea de app", "Una app para gestionar notas", "Personal", false, 1_755_800_000L),
    Note(4, "Vacaciones", "Reservar hotel", "Personal", true, 1_755_700_000L)
)

@Preview(name = "Sidebar - Teléfono", device = "spec:width=411dp,height=891dp,dpi=420")
@Composable
fun NotesSidebarPanePhonePreview() {
    MaterialTheme {
        NotesSidebarPaneContent(
            categories = listOf("Trabajo", "Personal", "Recetas"),
            selectedCategory = null,
            showFavoritesOnly = false,
            notes = previewNotes,
            isExpanded = false,
            onAllNotesClick = {},
            onFavoritesClick = {},
            onCategoryClick = {},
            onNewNote = {},
            onToggleListStyle = {}
        )
    }
}

@Preview(name = "Sidebar - Tablet", device = "spec:width=1280dp,height=800dp,dpi=240")
@Composable
fun NotesSidebarPaneTabletPreview() {
    MaterialTheme {
        NotesSidebarPaneContent(
            categories = listOf("Trabajo", "Personal", "Recetas"),
            selectedCategory = "Trabajo",
            showFavoritesOnly = false,
            notes = previewNotes,
            isExpanded = true,
            onAllNotesClick = {},
            onFavoritesClick = {},
            onCategoryClick = {},
            onNewNote = {},
            pendingSyncCount = 2,
            conflictCount = 1
        )
    }
}
// endregion

/**
 * Filter item following the same pattern as BookmarksSidebarPaneContent.
 * Uses Surface with shapes.medium and primaryContainer for selection.
 */
@Composable
private fun SidebarFilterItem(
    icon: ImageVector,
    title: String,
    isSelected: Boolean,
    onClick: () -> Unit,
    count: Int? = null,
    shape: androidx.compose.ui.graphics.Shape = MaterialTheme.shapes.medium
) {
    Surface(
        onClick = onClick,
        color = if (isSelected) {
            MaterialTheme.colorScheme.primaryContainer
        } else {
            MaterialTheme.colorScheme.surfaceContainer
        },
        shape = shape
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (isSelected) {
                    MaterialTheme.colorScheme.onPrimaryContainer
                } else {
                    MaterialTheme.colorScheme.primary
                }
            )

            Spacer(modifier = Modifier.width(12.dp))

            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                color = if (isSelected) {
                    MaterialTheme.colorScheme.onPrimaryContainer
                } else {
                    MaterialTheme.colorScheme.onSurface
                },
                modifier = Modifier.weight(1f)
            )

            if (count != null) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = if (isSelected) {
                        MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.15f)
                    } else {
                        MaterialTheme.colorScheme.primary.copy(alpha = 0.1f)
                    }
                ) {
                    Text(
                        text = count.toString(),
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                        style = MaterialTheme.typography.labelSmall,
                        color = if (isSelected) {
                            MaterialTheme.colorScheme.onPrimaryContainer
                        } else {
                            MaterialTheme.colorScheme.primary
                        }
                    )
                }
            }
        }
    }
}
