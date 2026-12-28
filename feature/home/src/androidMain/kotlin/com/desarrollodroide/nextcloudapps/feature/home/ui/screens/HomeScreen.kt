package com.desarrollodroide.nextcloudapps.feature.home.ui.screens

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Checklist
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Luggage
import androidx.compose.material.icons.filled.RssFeed
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.automirrored.filled.StickyNote2
import androidx.compose.material.icons.filled.ViewKanban
import androidx.compose.material.icons.outlined.Apps
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.desarrollodroide.nextcloudapps.feature.home.ui.models.NextcloudApp
import com.desarrollodroide.nextcloudapps.feature.home.ui.components.AppTile
import com.desarrollodroide.nextcloudapps.feature.ui.components.ExpressiveAccent
import com.desarrollodroide.nextcloudapps.feature.ui.components.ExpressiveShape
import com.desarrollodroide.nextcloudapps.feature.ui.components.asShape
import com.desarrollodroide.nextcloudapps.feature.ui.components.colors
import com.desarrollodroide.nextcloudapps.home.R
import com.desarrollodroide.nextcloudapps.ui.R as UiR

/**
 * How each tile is drawn: accent, resting shape and pressed shape.
 *
 * It lives here and not in [NextcloudApp] because these are design decisions, not model ones,
 * and because "More apps" is a tile that matches no app of the enum: it sums up all the
 * upcoming ones.
 */
private data class HomeTile(
    val key: String,
    @param:StringRes val label: Int,
    @param:StringRes val description: Int,
    val icon: ImageVector,
    val accent: ExpressiveAccent,
    val restShape: ExpressiveShape,
    val pressShape: ExpressiveShape,
    val app: NextcloudApp? = null,
    @param:StringRes val badgeLabel: Int? = null,
    val dimmed: Boolean = false,
) {
    /** `home_tile_deck`, `home_tile_more`…: the identifiers of the UI tests. */
    val testTag: String get() = app?.testTag ?: "home_tile_$key"
}

private val HOME_TILES = listOf(
    HomeTile(
        key = "deck",
        label = UiR.string.common_deck,
        description = R.string.home_kanban_project_management,
        // A kanban board says what Deck is much better than the generic Dashboard square.
        icon = Icons.Filled.ViewKanban,
        accent = ExpressiveAccent.Coral,
        restShape = ExpressiveShape.Clover,
        pressShape = ExpressiveShape.Squircle,
        app = NextcloudApp.DECK,
    ),
    HomeTile(
        key = "bookmarks",
        label = UiR.string.common_bookmarks,
        description = R.string.home_save_your_favorite_links,
        icon = Icons.Filled.Bookmark,
        accent = ExpressiveAccent.Sky,
        restShape = ExpressiveShape.Cookie,
        pressShape = ExpressiveShape.Clover,
        app = NextcloudApp.BOOKMARKS,
    ),
    HomeTile(
        key = "news",
        label = UiR.string.common_news,
        description = R.string.home_rss_feed_reader,
        icon = Icons.Filled.RssFeed,
        accent = ExpressiveAccent.Gold,
        restShape = ExpressiveShape.Sunny,
        pressShape = ExpressiveShape.Burst,
        app = NextcloudApp.NEWS,
    ),
    HomeTile(
        key = "notes",
        label = UiR.string.common_notes,
        description = R.string.home_markdown_notes,
        icon = Icons.AutoMirrored.Filled.StickyNote2,
        accent = ExpressiveAccent.Sage,
        restShape = ExpressiveShape.Flower,
        pressShape = ExpressiveShape.Squircle,
        app = NextcloudApp.NOTES,
    ),
    HomeTile(
        key = "tripbook",
        label = R.string.home_tripbook,
        description = R.string.home_places_and_trips,
        icon = Icons.Filled.Luggage,
        accent = ExpressiveAccent.Rose,
        restShape = ExpressiveShape.Burst,
        pressShape = ExpressiveShape.Sunny,
        app = NextcloudApp.TRIPBOOK,
    ),
    HomeTile(
        key = "tasks",
        label = UiR.string.common_tasks,
        description = R.string.home_todos_also_offline,
        icon = Icons.Filled.Checklist,
        accent = ExpressiveAccent.Teal,
        restShape = ExpressiveShape.Diamond,
        pressShape = ExpressiveShape.Squircle,
        app = NextcloudApp.TASKS,
    ),
    HomeTile(
        key = "more",
        label = R.string.home_more_apps,
        description = R.string.home_coming_soon,
        icon = Icons.Outlined.Apps,
        accent = ExpressiveAccent.Lilac,
        restShape = ExpressiveShape.Pentagon,
        pressShape = ExpressiveShape.Clover,
        badgeLabel = R.string.home_soon,
        dimmed = true,
    ),
)

/**
 * The suite launcher. Material 3 Expressive design.
 *
 * Everything —the icon row, the greeting and the grid— is a single block that scrolls together,
 * and the colour is concentrated in the icon shape instead of painting a whole card. With five
 * tiles that is what keeps the screen from looking like a board of colours.
 */
@Composable
fun HomeScreen(
    onAppClick: (NextcloudApp) -> Unit,
    onSettingsClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.surface,
    ) { innerPadding ->
        LazyVerticalGrid(
            // Adaptive: on phones it gives the 2 columns of the design, and on tablets the grid fills itself instead of
            // leaving half the screen empty.
            columns = GridCells.Adaptive(minSize = 150.dp),
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 32.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            // Aligned to the top, on tablets too: centring it would move the header —icon and settings— to mid-screen.
            // The gap below on tablets is accepted.
            verticalArrangement = Arrangement.spacedBy(32.dp),
        ) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                HomeHeader(onSettingsClick = onSettingsClick)
            }

            for (tile in HOME_TILES) {
                item(key = tile.key) {
                    AppTile(
                        label = stringResource(tile.label),
                        description = stringResource(tile.description),
                        icon = tile.icon,
                        accent = tile.accent.colors(),
                        restShape = tile.restShape,
                        pressShape = tile.pressShape,
                        modifier = Modifier.testTag(tile.testTag),
                        // "More apps" has no onClick: with nowhere to go, a button that
                        // sinks and does nothing is worse than a tile that cannot be pressed.
                        onClick = tile.app?.let { app -> { onAppClick(app) } },
                        badgeLabel = tile.badgeLabel?.let { stringResource(it) },
                        dimmed = tile.dimmed,
                    )
                }
            }
        }
    }
}

@Composable
private fun HomeHeader(onSettingsClick: () -> Unit) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            // The design puts this row 8dp from the edge and the text at 20dp, but here the
            // header is a grid item and inherits its 20dp gutter: pulling it further out
            // would need a negative padding that would break the clipping while scrolling.
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // A mark, not a control: it has no action in the design, so it is a shape and not
            // a button — otherwise it would look tappable and then not respond.
            Box(
                modifier = Modifier
                    .size(46.dp)
                    .clip(ExpressiveShape.Squircle.asShape())
                    .background(MaterialTheme.colorScheme.secondaryContainer),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Filled.GridView,
                    contentDescription = null,
                    modifier = Modifier.size(23.dp),
                    tint = MaterialTheme.colorScheme.onSecondaryContainer,
                )
            }

            IconButton(
                onClick = onSettingsClick,
                modifier = Modifier
                    .size(46.dp)
                    .testTag("home_settings"),
            ) {
                Icon(
                    imageVector = Icons.Filled.Settings,
                    contentDescription = stringResource(UiR.string.common_settings),
                    modifier = Modifier.size(23.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        Text(
            text = stringResource(UiR.string.common_apps_for_nextcloud),
            modifier = Modifier.padding(top = 20.dp),
            style = MaterialTheme.typography.headlineMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            text = buildAnnotatedString {
                append(stringResource(R.string.home_welcome))
                withStyle(SpanStyle(color = MaterialTheme.colorScheme.primary)) {
                    append(stringResource(R.string.home_back))
                }
            },
            modifier = Modifier.padding(top = 14.dp),
            style = MaterialTheme.typography.displaySmall,
            fontWeight = FontWeight.ExtraBold,
            letterSpacing = (-0.8).sp,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Text(
            text = stringResource(R.string.home_choose_an_app_to_get_started),
            // No `bottom`: the grid already puts 32dp between rows and the header is one of them, so adding it here
            // would leave 64dp of dead space under the greeting.
            modifier = Modifier.padding(top = 8.dp),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
