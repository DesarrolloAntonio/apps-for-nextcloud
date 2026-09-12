package com.desarrollodroide.nextcloudapps.feature.home.ui.screens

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
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.RssFeed
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.StickyNote2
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
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.desarrollodroide.nextcloudapps.feature.home.model.NextcloudApp
import com.desarrollodroide.nextcloudapps.feature.home.ui.components.AppTile
import com.desarrollodroide.nextcloudapps.feature.ui.components.ExpressiveAccent
import com.desarrollodroide.nextcloudapps.feature.ui.components.ExpressiveShape
import com.desarrollodroide.nextcloudapps.feature.ui.components.asShape
import com.desarrollodroide.nextcloudapps.feature.ui.components.colors

/**
 * Cómo se pinta cada baldosa: acento, forma en reposo y forma al pulsar.
 *
 * Vive aquí y no en [NextcloudApp] porque son decisiones del lienzo de Claude Design, no del
 * modelo — y porque "More apps" es una baldosa que no se corresponde con ninguna app del
 * enum, sino que resume todas las que están por venir.
 */
private data class HomeTile(
    val key: String,
    val label: String,
    val description: String,
    val icon: ImageVector,
    val accent: ExpressiveAccent,
    val restShape: ExpressiveShape,
    val pressShape: ExpressiveShape,
    val app: NextcloudApp? = null,
    val badgeLabel: String? = null,
    val dimmed: Boolean = false,
) {
    /** `home_tile_deck`, `home_tile_more`… — los que ya usan los tests de UI. */
    val testTag: String get() = app?.testTag ?: "home_tile_$key"
}

private val HOME_TILES = listOf(
    HomeTile(
        key = "deck",
        label = "Deck",
        description = "Kanban project management",
        // El diseño cambia el icono: un tablero kanban dice qué es Deck mucho mejor que el
        // cuadrado genérico de Dashboard que había antes.
        icon = Icons.Filled.ViewKanban,
        accent = ExpressiveAccent.Coral,
        restShape = ExpressiveShape.Clover,
        pressShape = ExpressiveShape.Squircle,
        app = NextcloudApp.DECK,
    ),
    HomeTile(
        key = "bookmarks",
        label = "Bookmarks",
        description = "Save your favorite links",
        icon = Icons.Filled.Bookmark,
        accent = ExpressiveAccent.Sky,
        restShape = ExpressiveShape.Cookie,
        pressShape = ExpressiveShape.Clover,
        app = NextcloudApp.BOOKMARKS,
    ),
    HomeTile(
        key = "news",
        label = "News",
        description = "RSS feed reader",
        icon = Icons.Filled.RssFeed,
        accent = ExpressiveAccent.Gold,
        restShape = ExpressiveShape.Sunny,
        pressShape = ExpressiveShape.Burst,
        app = NextcloudApp.NEWS,
    ),
    HomeTile(
        key = "notes",
        label = "Notes",
        description = "Markdown notes",
        icon = Icons.Filled.StickyNote2,
        accent = ExpressiveAccent.Sage,
        restShape = ExpressiveShape.Flower,
        pressShape = ExpressiveShape.Squircle,
        app = NextcloudApp.NOTES,
    ),
    HomeTile(
        key = "more",
        label = "More apps",
        description = "Coming soon",
        icon = Icons.Outlined.Apps,
        accent = ExpressiveAccent.Lilac,
        restShape = ExpressiveShape.Pentagon,
        pressShape = ExpressiveShape.Clover,
        badgeLabel = "SOON",
        dimmed = true,
    ),
)

/**
 * Lanzador de la suite. Rediseño Material 3 Expressive del lienzo de Claude Design
 * ("Nextcloud apps Android", pantalla *01 — Home*).
 *
 * Cambia el planteamiento respecto a la versión de tarjetas: fuera el `LargeTopAppBar` que
 * colapsaba y fuera los contenedores de 140dp. Ahora todo —la fila de iconos, el saludo y la
 * rejilla— es un único bloque que hace scroll a la vez, y el color se concentra en la forma
 * del icono en lugar de pintar una tarjeta entera. Con cinco baldosas eso es lo que evita que
 * la pantalla parezca un tablero de colores.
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
            // Adaptativo en vez de las 2 columnas fijas del diseño: en el móvil salen 2
            // igualmente, y en tablet la rejilla se llena sola en lugar de dejar media
            // pantalla vacía.
            columns = GridCells.Adaptive(minSize = 150.dp),
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 32.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            // QA-A6-01: en tablet las 6 baldosas caben en una fila y la pantalla se quedaba con la
            // mitad de abajo vacía, con todo apelotonado arriba. Con la alineación centrada el
            // hueco sobrante se reparte y el bloque queda en medio; donde el contenido llena o se
            // desborda —el teléfono— se comporta exactamente igual que antes.
            verticalArrangement = Arrangement.spacedBy(32.dp, Alignment.CenterVertically),
        ) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                HomeHeader(onSettingsClick = onSettingsClick)
            }

            for (tile in HOME_TILES) {
                item(key = tile.key) {
                    AppTile(
                        label = tile.label,
                        description = tile.description,
                        icon = tile.icon,
                        accent = tile.accent.colors(),
                        restShape = tile.restShape,
                        pressShape = tile.pressShape,
                        modifier = Modifier.testTag(tile.testTag),
                        // "More apps" no lleva onClick: sin destino al que ir, un botón que
                        // se hunde y no hace nada es peor que una baldosa que no se pulsa.
                        onClick = tile.app?.let { app -> { onAppClick(app) } },
                        badgeLabel = tile.badgeLabel,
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
            // El lienzo pone esta fila a 8dp del borde y el texto a 20dp, pero aquí la
            // cabecera es un item de la rejilla y hereda su gutter de 20dp: sacarla más
            // pediría un padding negativo que rompería el recorte al hacer scroll.
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // Marca, no control: en el diseño no lleva acción, así que va como forma y no
            // como botón — así no aparece pulsable y luego no responde.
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
                    contentDescription = "Settings",
                    modifier = Modifier.size(23.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        Text(
            text = "Nextcloud Apps",
            modifier = Modifier.padding(top = 20.dp),
            style = MaterialTheme.typography.headlineMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            text = buildAnnotatedString {
                append("Welcome ")
                withStyle(SpanStyle(color = MaterialTheme.colorScheme.primary)) {
                    append("back!")
                }
            },
            modifier = Modifier.padding(top = 14.dp),
            style = MaterialTheme.typography.displaySmall,
            fontWeight = FontWeight.ExtraBold,
            letterSpacing = (-0.8).sp,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Text(
            text = "Choose an app to get started",
            // Sin `bottom`: la rejilla ya separa 32dp entre filas y la cabecera es una de ellas,
            // así que ponerlo aquí sumaba y dejaba 64dp de hueco muerto bajo el saludo.
            modifier = Modifier.padding(top = 8.dp),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
