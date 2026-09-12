package com.desarrollodroide.nextcloudapps.feature.news.ui.adaptive

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.automirrored.outlined.Sort
import androidx.compose.material.icons.outlined.AlignHorizontalRight
import androidx.compose.material.icons.outlined.Drafts
import androidx.compose.material.icons.outlined.FolderOff
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Opacity
import androidx.compose.material.icons.outlined.OpenInBrowser
import androidx.compose.material.icons.outlined.PhotoSizeSelectLarge
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.RssFeed
import androidx.compose.material.icons.outlined.SwipeLeft
import androidx.compose.material.icons.outlined.SwipeRight
import androidx.compose.material.icons.outlined.SwipeVertical
import androidx.compose.material.icons.outlined.Tag
import androidx.compose.material.icons.outlined.UnfoldMore
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.desarrollodroide.nextcloudapps.feature.news.ui.models.NewsSortOption
import com.desarrollodroide.nextcloudapps.feature.news.ui.models.FolderTapBehavior
import com.desarrollodroide.nextcloudapps.feature.news.ui.models.ImagePosition
import com.desarrollodroide.nextcloudapps.feature.news.ui.models.ImageSize
import com.desarrollodroide.nextcloudapps.feature.news.ui.models.NewsSettings
import com.desarrollodroide.nextcloudapps.feature.news.ui.models.NewsSwipeAction
import com.desarrollodroide.nextcloudapps.feature.ui.components.BackdropBlurTopBar
import com.desarrollodroide.nextcloudapps.feature.ui.components.ExpressiveShape
import com.desarrollodroide.nextcloudapps.feature.ui.components.SettingsGroup
import com.desarrollodroide.nextcloudapps.feature.ui.components.SettingsRow
import com.desarrollodroide.nextcloudapps.feature.ui.components.SettingsSectionHeader
import com.desarrollodroide.nextcloudapps.feature.ui.components.backdropBlurSource
import com.desarrollodroide.nextcloudapps.feature.ui.components.rememberBackdropBlurState

/**
 * Content for the settings pane in the adaptive layout.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NewsSettingsPaneContent(
    settings: NewsSettings,
    onSettingsChange: (NewsSettings) -> Unit,
    onBackClick: (() -> Unit)?
) {
    val scrollState = rememberScrollState()
    val uriHandler = LocalUriHandler.current
    val backdropBlur = rememberBackdropBlurState()

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background
    ) {
        // No background wash here — Settings stays on a flat surface like the
        // News list panes, the Haze top bar gives all the visual layering.

        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = Color.Transparent,
            topBar = {
                BackdropBlurTopBar(state = backdropBlur) {
                TopAppBar(
                    title = {
                        Text(
                            text = "News Settings",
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
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = Color.Transparent,
                        scrolledContainerColor = Color.Transparent
                    )
                )
                }
            }
        ) { paddingValues ->
            val topInset = paddingValues.calculateTopPadding()
            val bottomInset = paddingValues.calculateBottomPadding()
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(
                        top = if (backdropBlur.isSupported) 0.dp else topInset,
                        bottom = if (backdropBlur.isSupported) 0.dp else bottomInset
                    )
                    .backdropBlurSource(backdropBlur)
                    .verticalScroll(scrollState)
                    // El mismo margen lateral que los Ajustes de la app: sin él los grupos se
                    // pegaban a los bordes y dejaban de leerse como bloques.
                    .padding(horizontal = 16.dp)
            ) {
                if (backdropBlur.isSupported) {
                    Spacer(modifier = Modifier.height(topInset))
                }
                // Las mismas piezas que los Ajustes de la app: `SettingsSectionHeader`,
                // `SettingsGroup` y `SettingsRow`, que viven en `feature/ui`. Esta pantalla las
                // tenía copiadas —seis composables privados: sección, interruptor, orden, gesto,
                // info y enlace— y por eso hacía el mismo trabajo con otra cara: sin iconos, sin
                // líneas separadoras y con el doble de aire. Copiar un componente es garantizar
                // que las dos copias se separen.
                SettingsSectionHeader(icon = Icons.Outlined.Visibility, label = "Display")
                SettingsGroup {
                    SettingsRow(
                        icon = Icons.Outlined.Image,
                        title = "Show thumbnails",
                        subtitle = "Display article images in the list",
                        restShape = ExpressiveShape.Cookie,
                        pressShape = ExpressiveShape.Clover,
                        onClick = { onSettingsChange(settings.copy(showThumbnails = !settings.showThumbnails)) },
                        trailing = {
                            Switch(
                                checked = settings.showThumbnails,
                                onCheckedChange = { onSettingsChange(settings.copy(showThumbnails = it)) },
                            )
                        },
                    )

                    if (settings.showThumbnails) {
                        NewsChoiceRow(
                            icon = Icons.Outlined.AlignHorizontalRight,
                            title = "Image position",
                            restShape = ExpressiveShape.Clover,
                            pressShape = ExpressiveShape.Squircle,
                            options = ImagePosition.entries,
                            selected = settings.imagePosition,
                            label = { it.displayName },
                            onSelect = { onSettingsChange(settings.copy(imagePosition = it)) },
                        )
                        NewsChoiceRow(
                            icon = Icons.Outlined.PhotoSizeSelectLarge,
                            title = "Image size",
                            restShape = ExpressiveShape.Sunny,
                            pressShape = ExpressiveShape.Burst,
                            options = ImageSize.entries,
                            selected = settings.imageSize,
                            label = { it.displayName },
                            onSelect = { onSettingsChange(settings.copy(imageSize = it)) },
                        )
                    }

                    SettingsRow(
                        icon = Icons.Outlined.Opacity,
                        title = "Dim read articles",
                        subtitle = "Reduce opacity of read articles",
                        restShape = ExpressiveShape.Cookie,
                        pressShape = ExpressiveShape.Clover,
                        onClick = { onSettingsChange(settings.copy(dimReadArticles = !settings.dimReadArticles)) },
                        trailing = {
                            Switch(
                                checked = settings.dimReadArticles,
                                onCheckedChange = { onSettingsChange(settings.copy(dimReadArticles = it)) },
                            )
                        },
                    )

                    SettingsRow(
                        icon = Icons.Outlined.FolderOff,
                        title = "Hide empty folders",
                        subtitle = "Don't show folders without feeds",
                        restShape = ExpressiveShape.Flower,
                        pressShape = ExpressiveShape.Clover,
                        showDivider = false,
                        onClick = { onSettingsChange(settings.copy(hideEmptyFolders = !settings.hideEmptyFolders)) },
                        trailing = {
                            Switch(
                                checked = settings.hideEmptyFolders,
                                onCheckedChange = { onSettingsChange(settings.copy(hideEmptyFolders = it)) },
                            )
                        },
                    )
                }

                SettingsSectionHeader(icon = Icons.Outlined.TouchApp, label = "Navigation")
                SettingsGroup {
                    // La explicación va como SUBTÍTULO de la fila, no como un párrafo suelto
                    // debajo del grupo: colgando ahí no se sabía a qué ajuste se refería.
                    NewsChoiceRow(
                        icon = Icons.Outlined.UnfoldMore,
                        title = "Expand folder by tapping",
                        subtitle = "Tap anywhere on the folder row to expand it. Long press to " +
                            "view all its articles.",
                        subtitleMaxLines = 3,
                        restShape = ExpressiveShape.Clover,
                        pressShape = ExpressiveShape.Squircle,
                        showDivider = false,
                        options = FolderTapBehavior.entries,
                        selected = settings.folderTapBehavior,
                        label = { it.displayName },
                        onSelect = { onSettingsChange(settings.copy(folderTapBehavior = it)) },
                    )
                }

                SettingsSectionHeader(icon = Icons.Outlined.MenuBook, label = "Reading")
                SettingsGroup {
                    SettingsRow(
                        icon = Icons.Outlined.Drafts,
                        title = "Mark as read when opened",
                        subtitle = "Automatically mark articles as read",
                        restShape = ExpressiveShape.Cookie,
                        pressShape = ExpressiveShape.Clover,
                        onClick = { onSettingsChange(settings.copy(markReadOnOpen = !settings.markReadOnOpen)) },
                        trailing = {
                            Switch(
                                checked = settings.markReadOnOpen,
                                onCheckedChange = { onSettingsChange(settings.copy(markReadOnOpen = it)) },
                            )
                        },
                    )
                    SettingsRow(
                        icon = Icons.Outlined.SwipeVertical,
                        title = "Mark as read on scroll",
                        subtitle = "Mark articles as read when scrolling past them",
                        restShape = ExpressiveShape.Clover,
                        pressShape = ExpressiveShape.Squircle,
                        onClick = { onSettingsChange(settings.copy(markReadOnScroll = !settings.markReadOnScroll)) },
                        trailing = {
                            Switch(
                                checked = settings.markReadOnScroll,
                                onCheckedChange = { onSettingsChange(settings.copy(markReadOnScroll = it)) },
                            )
                        },
                    )
                    SettingsRow(
                        icon = Icons.Outlined.OpenInBrowser,
                        title = "Open links in browser",
                        subtitle = if (settings.openInExternalBrowser) {
                            "Links open in external browser"
                        } else {
                            "Links open in in-app browser"
                        },
                        restShape = ExpressiveShape.Sunny,
                        pressShape = ExpressiveShape.Burst,
                        showDivider = false,
                        onClick = { onSettingsChange(settings.copy(openInExternalBrowser = !settings.openInExternalBrowser)) },
                        trailing = {
                            Switch(
                                checked = settings.openInExternalBrowser,
                                onCheckedChange = { onSettingsChange(settings.copy(openInExternalBrowser = it)) },
                            )
                        },
                    )
                }

                SettingsSectionHeader(icon = Icons.Outlined.Sync, label = "Sync")
                SettingsGroup {
                    SettingsRow(
                        icon = Icons.Outlined.Refresh,
                        title = "Refresh on app open",
                        subtitle = "Sync articles when opening the app",
                        restShape = ExpressiveShape.Flower,
                        pressShape = ExpressiveShape.Clover,
                        showDivider = false,
                        onClick = { onSettingsChange(settings.copy(refreshOnOpen = !settings.refreshOnOpen)) },
                        trailing = {
                            Switch(
                                checked = settings.refreshOnOpen,
                                onCheckedChange = { onSettingsChange(settings.copy(refreshOnOpen = it)) },
                            )
                        },
                    )
                }

                SettingsSectionHeader(icon = Icons.Outlined.Article, label = "Articles")
                SettingsGroup {
                    // QA-A4-04: esto escribía `sortNewestFirst` y la lista ordena por
                    // `sortOption` — dos preferencias distintas—, así que el ajuste no hacía nada.
                    // Se escriben las dos para no dejar la vieja mintiendo si alguien la lee.
                    NewsChoiceRow(
                        icon = Icons.AutoMirrored.Outlined.Sort,
                        title = "Sort order",
                        restShape = ExpressiveShape.Cookie,
                        pressShape = ExpressiveShape.Clover,
                        options = NewsSortOption.entries,
                        selected = settings.sortOption,
                        label = { it.displayName },
                        onSelect = { opcion ->
                            onSettingsChange(
                                settings.copy(
                                    sortOption = opcion,
                                    sortNewestFirst = opcion == NewsSortOption.NEWEST_FIRST
                                )
                            )
                        },
                    )
                    NewsChoiceRow(
                        icon = Icons.Outlined.SwipeLeft,
                        title = "Swipe left action",
                        restShape = ExpressiveShape.Clover,
                        pressShape = ExpressiveShape.Squircle,
                        options = NewsSwipeAction.entries,
                        selected = settings.swipeLeftAction,
                        label = { it.displayName },
                        onSelect = { onSettingsChange(settings.copy(swipeLeftAction = it)) },
                    )
                    NewsChoiceRow(
                        icon = Icons.Outlined.SwipeRight,
                        title = "Swipe right action",
                        restShape = ExpressiveShape.Sunny,
                        pressShape = ExpressiveShape.Burst,
                        showDivider = false,
                        options = NewsSwipeAction.entries,
                        selected = settings.swipeRightAction,
                        label = { it.displayName },
                        onSelect = { onSettingsChange(settings.copy(swipeRightAction = it)) },
                    )
                }

                SettingsSectionHeader(icon = Icons.Outlined.Info, label = "About")
                SettingsGroup {
                    SettingsRow(
                        icon = Icons.Outlined.Tag,
                        title = "Version",
                        restShape = ExpressiveShape.Cookie,
                        pressShape = ExpressiveShape.Clover,
                        trailing = {
                            Text(
                                text = "1.0.0",
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        },
                    )
                    SettingsRow(
                        icon = Icons.Outlined.RssFeed,
                        title = "Nextcloud News",
                        subtitle = "apps.nextcloud.com/apps/news",
                        restShape = ExpressiveShape.Sunny,
                        pressShape = ExpressiveShape.Burst,
                        showDivider = false,
                        onClick = { uriHandler.openUri("https://apps.nextcloud.com/apps/news") },
                        trailing = {
                            Icon(
                                imageVector = Icons.AutoMirrored.Outlined.OpenInNew,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        },
                    )
                }

                Spacer(
                    modifier = Modifier.height(
                        if (backdropBlur.isSupported) 32.dp + bottomInset else 32.dp
                    )
                )
            }
        }
    }
}

/**
 * Una fila de ajuste con varias opciones: la píldora de la derecha las cicla en un menú.
 *
 * Existe para no repetir seis veces el mismo `ExposedDropdownMenuBox` —posición de imagen, tamaño,
 * orden, los dos gestos y el despliegue de carpetas eran seis composables privados idénticos salvo
 * por el tipo—.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun <T> NewsChoiceRow(
    icon: ImageVector,
    title: String,
    options: List<T>,
    selected: T,
    label: (T) -> String,
    onSelect: (T) -> Unit,
    subtitle: String? = null,
    subtitleMaxLines: Int = 2,
    restShape: ExpressiveShape = ExpressiveShape.Cookie,
    pressShape: ExpressiveShape = ExpressiveShape.Clover,
    showDivider: Boolean = true,
) {
    var expanded by remember { mutableStateOf(false) }

    SettingsRow(
        icon = icon,
        title = title,
        subtitle = subtitle,
        subtitleMaxLines = subtitleMaxLines,
        restShape = restShape,
        pressShape = pressShape,
        showDivider = showDivider,
        trailing = {
            ExposedDropdownMenuBox(
                expanded = expanded,
                onExpandedChange = { expanded = it },
            ) {
                OutlinedButton(
                    onClick = { expanded = true },
                    modifier = Modifier.menuAnchor(MenuAnchorType.PrimaryNotEditable),
                    contentPadding = PaddingValues(start = 20.dp, end = 12.dp),
                ) {
                    Text(text = label(selected), style = MaterialTheme.typography.labelLarge)
                    Icon(imageVector = Icons.Default.ArrowDropDown, contentDescription = null)
                }
                ExposedDropdownMenu(
                    expanded = expanded,
                    onDismissRequest = { expanded = false },
                ) {
                    options.forEach { option ->
                        DropdownMenuItem(
                            text = { Text(label(option)) },
                            onClick = {
                                onSelect(option)
                                expanded = false
                            },
                            trailingIcon = if (option == selected) {
                                { Icon(Icons.Default.Check, contentDescription = null) }
                            } else {
                                null
                            },
                        )
                    }
                }
            }
        },
    )
}
