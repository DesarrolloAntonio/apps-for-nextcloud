package com.desarrollodroide.nextcloudapps.feature.home.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.desarrollodroide.nextcloudapps.feature.home.model.NextcloudApp
import com.desarrollodroide.nextcloudapps.feature.home.ui.components.AppCard
import com.desarrollodroide.nextcloudapps.feature.home.ui.components.ComingSoonCard
import com.desarrollodroide.nextcloudapps.feature.ui.components.brandTopWash

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    onAppClick: (NextcloudApp) -> Unit,
    onSettingsClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    // M3 Expressive: LargeTopAppBar gives a display-sized title that collapses
    // to the regular size as the user scrolls — gives the launcher real
    // editorial weight on first impression without permanently eating space.
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()

    Scaffold(
        modifier = modifier
            .fillMaxSize()
            // Subtle brand wash at the top, fades to surface by mid-screen.
            .brandTopWash()
            .nestedScroll(scrollBehavior.nestedScrollConnection),
        // Transparent so the wash shows through.
        containerColor = Color.Transparent,
        topBar = {
            LargeTopAppBar(
                title = {
                    Text(
                        text = "Nextcloud Apps",
                        fontWeight = FontWeight.Bold
                    )
                },
                navigationIcon = {
                    Icon(
                        imageVector = Icons.Default.Apps,
                        contentDescription = null,
                        modifier = Modifier
                            .padding(start = 16.dp)
                            .size(28.dp),
                        tint = MaterialTheme.colorScheme.primary
                    )
                },
                actions = {
                    FilledIconButton(
                        onClick = onSettingsClick,
                        modifier = Modifier.testTag("home_settings"),
                        colors = IconButtonDefaults.filledIconButtonColors(
                            containerColor = MaterialTheme.colorScheme.surfaceVariant,
                            contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    ) {
                        Icon(
                            imageVector = Icons.Default.Settings,
                            contentDescription = "Settings"
                        )
                    }
                },
                // Transparent so the wash shows through both states.
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = Color.Transparent,
                    scrolledContainerColor = Color.Transparent
                ),
                scrollBehavior = scrollBehavior
            )
        }
    ) { paddingValues ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
        ) {
            // Welcome — display-sized, with the second half coloured to give
            // the screen a focal point without painting a whole background.
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(top = 8.dp, bottom = 28.dp)
            ) {
                Text(
                    text = buildAnnotatedString {
                        append("Welcome ")
                        withStyle(SpanStyle(color = MaterialTheme.colorScheme.primary)) {
                            append("back!")
                        }
                    },
                    style = MaterialTheme.typography.displaySmall,
                    fontWeight = FontWeight.Bold
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "Choose an app to get started",
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            // Apps grid — adaptive for tablets.
            LazyVerticalGrid(
                columns = GridCells.Adaptive(minSize = 170.dp),
                contentPadding = PaddingValues(
                    start = 20.dp,
                    end = 20.dp,
                    bottom = 20.dp
                ),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                item { AppCard(app = NextcloudApp.DECK, onClick = { onAppClick(NextcloudApp.DECK) }) }
                item { AppCard(app = NextcloudApp.BOOKMARKS, onClick = { onAppClick(NextcloudApp.BOOKMARKS) }) }
                item { AppCard(app = NextcloudApp.NEWS, onClick = { onAppClick(NextcloudApp.NEWS) }) }
                item { AppCard(app = NextcloudApp.NOTES, onClick = { onAppClick(NextcloudApp.NOTES) }) }
                item { ComingSoonCard() }
            }
        }
    }
}
