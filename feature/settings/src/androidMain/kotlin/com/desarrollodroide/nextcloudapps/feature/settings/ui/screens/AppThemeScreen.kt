package com.desarrollodroide.nextcloudapps.feature.settings.ui.screens

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.outlined.AttachFile
import androidx.compose.material.icons.outlined.Brightness4
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.Event
import androidx.compose.material.icons.outlined.LightMode
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.Wallpaper
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.desarrollodroide.nextcloudapps.common.constants.ThemeMode
import com.desarrollodroide.nextcloudapps.feature.ui.components.SettingsSectionHeader
import com.desarrollodroide.nextcloudapps.feature.settings.ui.components.ThemeColor
import com.desarrollodroide.nextcloudapps.feature.settings.ui.components.ThemeColors
import com.desarrollodroide.nextcloudapps.feature.ui.components.ExpressiveShape
import com.desarrollodroide.nextcloudapps.feature.settings.platform.PlatformActionsProvider
import com.desarrollodroide.nextcloudapps.feature.settings.viewmodel.SettingsViewModel
import com.desarrollodroide.nextcloudapps.feature.ui.components.asShape
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.foundation.BorderStroke

/**
 * *App Theme*, del lienzo de Claude Design («Nextcloud apps Android», *06 — App Theme*).
 *
 * Sustituye al `ThemeDialog`, que metía el modo, las nueve paletas y el color del fondo de
 * pantalla en un `AlertDialog`: la rejilla de nueve cuadraditos salía a ~44dp por celda, sin
 * espacio para el nombre de cada paleta, y del resultado no se veía nada porque el propio diálogo
 * tapaba la app.
 *
 * Aquí **la pantalla ES la vista previa**: elegir aplica en el acto —ya lo hacía— y como el tema
 * es global, el bloque de ejemplo, los botones, las formas y esta misma página se recolorean
 * enteros. No es una maqueta de «así quedaría»: es la app pintada con lo que acabas de tocar, que
 * es lo único que no puede mentir.
 */
@Composable
fun AppThemeScreen(
    themeMode: ThemeMode,
    seedColor: Int?,
    useDynamicColors: Boolean,
    showDynamicColorsOption: Boolean,
    onThemeModeChanged: (ThemeMode) -> Unit,
    onSeedColorSelected: (Int?) -> Unit,
    onDynamicColorsChanged: (Boolean) -> Unit,
    onBackClick: () -> Unit,
) {
    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.surface,
    ) { paddingValues ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
                .verticalScroll(rememberScrollState())
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 8.dp, end = 8.dp, top = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = onBackClick, modifier = Modifier.size(48.dp)) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Back",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Text(
                    text = "App Theme",
                    modifier = Modifier.padding(start = 8.dp),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = (-0.2).sp,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(top = 24.dp)
            ) {
                Text(
                    text = "Pick a palette",
                    style = MaterialTheme.typography.displaySmall,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = (-0.8).sp,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = "Every surface, label and board color comes from one source",
                    modifier = Modifier.padding(top = 8.dp),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            ThemePreview(
                caption = themeCaption(themeMode, seedColor, useDynamicColors),
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 28.dp),
            )

            Column(modifier = Modifier.padding(horizontal = 16.dp)) {
                SettingsSectionHeader(icon = Icons.Outlined.Brightness4, label = "Mode")
                ThemeModeGroup(current = themeMode, onSelect = onThemeModeChanged)
                if (themeMode == ThemeMode.AUTO) {
                    Text(
                        text = "Follows the system theme.",
                        modifier = Modifier.padding(start = 10.dp, top = 12.dp),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            if (showDynamicColorsOption) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp)
                        .padding(top = 32.dp)
                ) {
                    SettingsSectionHeader(icon = Icons.Outlined.Wallpaper, label = "Wallpaper")
                    WallpaperTile(
                        checked = useDynamicColors,
                        onCheckedChange = onDynamicColorsChanged,
                    )
                }
            }

            Column(modifier = Modifier.padding(top = 32.dp)) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    SettingsSectionHeader(icon = Icons.Outlined.Palette, label = "Palette")
                    if (useDynamicColors) {
                        Text(
                            text = "Off while wallpaper colors are on",
                            modifier = Modifier.padding(start = 10.dp, bottom = 12.dp),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                PaletteRow(
                    seedColor = seedColor,
                    dimmed = useDynamicColors,
                    // Elegir una paleta ES la intención de usarla, así que apaga el color del
                    // fondo de pantalla, que gana sobre ella (AND-730). Sin esto se quedaba una
                    // paleta marcada con la app pintada de otro color.
                    onSelect = { seed ->
                        if (useDynamicColors) onDynamicColorsChanged(false)
                        onSeedColorSelected(seed)
                    },
                )
            }

            Spacer(modifier = Modifier.height(40.dp))
        }
    }
}

/** «Auto · Light · Terracotta» — qué se está viendo exactamente, en una línea. */
private fun themeCaption(mode: ThemeMode, seedColor: Int?, dynamic: Boolean): String {
    val modeText = when (mode) {
        ThemeMode.AUTO -> "Auto"
        ThemeMode.LIGHT -> "Light"
        ThemeMode.DARK -> "Dark"
    }
    val paletteText = when {
        dynamic -> "Wallpaper colors"
        else -> ThemeColors.firstOrNull { it.seed == seedColor }?.name ?: "Custom"
    }
    return "$modeText · $paletteText"
}

/**
 * El bloque de ejemplo: una fila de tablero, una tarjeta y los tres botones.
 *
 * No lleva colores propios —todo sale de `MaterialTheme.colorScheme`—, así que cambia solo cuando
 * cambia el tema. Enseña a la vez los tres sitios donde el color se nota: una superficie
 * (`surfaceContainerLow`), un contenedor de acento (`primaryContainer`) y los botones.
 */
@Composable
private fun ThemePreview(caption: String, modifier: Modifier = Modifier) {
    Card(
        modifier = modifier
            .fillMaxWidth()
            .testTag("theme_preview"),
        shape = RoundedCornerShape(32.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
        ),
    ) {
        Column(modifier = Modifier.padding(18.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(ExpressiveShape.Clover.asShape())
                        .background(MaterialTheme.colorScheme.primaryContainer),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Palette,
                        contentDescription = null,
                        modifier = Modifier.size(22.dp),
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    )
                }
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(start = 12.dp)
                ) {
                    Text(
                        text = "Turismo",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = "1 member",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                // Sin `onCheckedChange`: es un ejemplo, no un ajuste. Con acción prometía guardar
                // algo que no existe.
                Switch(checked = true, onCheckedChange = null)
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 16.dp)
                    .clip(RoundedCornerShape(20.dp))
                    .background(MaterialTheme.colorScheme.primaryContainer)
                    .padding(14.dp)
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("ruta", "ciudad").forEach { label ->
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(
                                    MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.14f)
                                )
                                .padding(horizontal = 10.dp, vertical = 3.dp),
                        )
                    }
                }
                Text(
                    text = "Laguardia",
                    modifier = Modifier.padding(top = 9.dp),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                )
                Row(
                    modifier = Modifier.padding(top = 9.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    PreviewMeta(Icons.Outlined.Event, "13 Nov")
                    PreviewMeta(Icons.Outlined.ChatBubbleOutline, "5")
                    PreviewMeta(Icons.Outlined.AttachFile, "2")
                }
            }

            // Botones de MUESTRA: enseñan los tres estilos con la paleta elegida, no hacen nada.
            // Eran `Button(onClick = {})`, o sea controles muertos —TalkBack los anunciaba como
            // botones y al tocarlos no pasaba nada (QA-A1-11)—. Ahora son dibujo: sin acción y
            // fuera del árbol de accesibilidad, que es lo que son.
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 16.dp)
                    .clearAndSetSemantics { },
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Button(onClick = {}, enabled = false, modifier = Modifier.weight(1f),
                    colors = ButtonDefaults.buttonColors(
                        disabledContainerColor = MaterialTheme.colorScheme.primary,
                        disabledContentColor = MaterialTheme.colorScheme.onPrimary,
                    )) { Text("Filled") }
                FilledTonalButton(onClick = {}, enabled = false, modifier = Modifier.weight(1f),
                    colors = ButtonDefaults.filledTonalButtonColors(
                        disabledContainerColor = MaterialTheme.colorScheme.secondaryContainer,
                        disabledContentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                    )) { Text("Tonal") }
                OutlinedButton(onClick = {}, enabled = false, modifier = Modifier.weight(1f),
                    colors = ButtonDefaults.outlinedButtonColors(
                        disabledContentColor = MaterialTheme.colorScheme.primary,
                    ),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)) { Text("Text") }
            }

            Text(
                text = caption,
                modifier = Modifier.padding(top = 14.dp),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun PreviewMeta(icon: ImageVector, text: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            modifier = Modifier.size(15.dp),
            tint = MaterialTheme.colorScheme.onPrimaryContainer,
        )
        Text(
            text = text,
            modifier = Modifier.padding(start = 4.dp),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onPrimaryContainer,
        )
    }
}

/**
 * Auto / Light / Dark, conectados. El elegido **crece** y se rellena; los otros se quedan como
 * píldoras de contorno. Es el grupo de botones de M3 Expressive: el peso visual cuenta cuál está
 * puesto sin necesidad de un check.
 */
@Composable
private fun ThemeModeGroup(current: ThemeMode, onSelect: (ThemeMode) -> Unit) {
    val entries = listOf(
        Triple(ThemeMode.AUTO, "Auto", Icons.Outlined.Brightness4),
        Triple(ThemeMode.LIGHT, "Light", Icons.Outlined.LightMode),
        Triple(ThemeMode.DARK, "Dark", Icons.Outlined.DarkMode),
    )
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        entries.forEach { (mode, label, icon) ->
            val selected = current == mode
            val weight by animateFloatAsState(
                targetValue = if (selected) 1.35f else 1f,
                label = "mode_weight",
            )
            val corner by animateDpAsState(
                targetValue = if (selected) 12.dp else 26.dp,
                label = "mode_corner",
            )
            val container by animateColorAsState(
                targetValue = if (selected) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.surface
                },
                label = "mode_container",
            )
            val content = if (selected) {
                MaterialTheme.colorScheme.onPrimary
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            }

            Row(
                modifier = Modifier
                    .weight(weight)
                    .height(52.dp)
                    .testTag("theme_mode_${mode.name.lowercase()}")
                    .clip(RoundedCornerShape(corner))
                    .background(container)
                    .then(
                        if (selected) {
                            Modifier
                        } else {
                            Modifier.border(
                                1.dp,
                                MaterialTheme.colorScheme.outlineVariant,
                                RoundedCornerShape(corner),
                            )
                        }
                    )
                    .clickable { onSelect(mode) },
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                    tint = content,
                )
                Text(
                    text = label,
                    modifier = Modifier.padding(start = 6.dp),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                    color = content,
                )
            }
        }
    }
}

/** «Wallpaper colors», con su interruptor. Encendido, se tiñe él mismo de lo que promete. */
@Composable
private fun WallpaperTile(checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    val container by animateColorAsState(
        targetValue = if (checked) {
            MaterialTheme.colorScheme.primaryContainer
        } else {
            MaterialTheme.colorScheme.surfaceContainerLow
        },
        label = "wallpaper_container",
    )
    val content = if (checked) {
        MaterialTheme.colorScheme.onPrimaryContainer
    } else {
        MaterialTheme.colorScheme.onSurface
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("theme_wallpaper_tile")
            .clip(RoundedCornerShape(32.dp))
            .background(container)
            .clickable { onCheckedChange(!checked) }
            .padding(horizontal = 18.dp, vertical = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(48.dp)
                .clip(ExpressiveShape.Flower.asShape())
                .background(
                    if (checked) {
                        content.copy(alpha = 0.18f)
                    } else {
                        MaterialTheme.colorScheme.secondaryContainer
                    }
                ),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Outlined.Wallpaper,
                contentDescription = null,
                modifier = Modifier.size(24.dp),
                tint = if (checked) content else MaterialTheme.colorScheme.onSecondaryContainer,
            )
        }
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(horizontal = 16.dp)
        ) {
            Text(
                text = "Wallpaper colors",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = content,
            )
            Text(
                text = "Takes the palette from your wallpaper",
                modifier = Modifier.padding(top = 2.dp),
                style = MaterialTheme.typography.bodyMedium,
                color = content.copy(alpha = 0.82f),
            )
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

/**
 * Las nueve semillas, en fila y con su nombre debajo.
 *
 * Cada una lleva **una forma distinta** —trébol, galleta, flor…—, y no es adorno: en la rejilla
 * vieja las nueve celdas eran el mismo cuadrado y sólo se distinguían por el color, que es
 * justo lo que un daltónico no ve. Con forma + nombre + color hay tres maneras de decir cuál es.
 */
@Composable
private fun PaletteRow(seedColor: Int?, dimmed: Boolean, onSelect: (Int?) -> Unit) {
    val shapes = remember {
        listOf(
            ExpressiveShape.Clover, ExpressiveShape.Cookie, ExpressiveShape.Flower,
            ExpressiveShape.Sunny, ExpressiveShape.Squircle, ExpressiveShape.Burst,
            ExpressiveShape.Pentagon, ExpressiveShape.Diamond, ExpressiveShape.Slate,
        )
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 24.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        ThemeColors.forEachIndexed { index, themeColor ->
            PaletteSwatch(
                themeColor = themeColor,
                shape = shapes[index % shapes.size],
                selected = !dimmed && seedColor == themeColor.seed,
                dimmed = dimmed,
                onClick = { onSelect(themeColor.seed) },
            )
        }
    }
}

@Composable
private fun PaletteSwatch(
    themeColor: ThemeColor,
    shape: ExpressiveShape,
    selected: Boolean,
    dimmed: Boolean,
    onClick: () -> Unit,
) {
    val inner by animateDpAsState(
        targetValue = if (selected) 50.dp else 42.dp,
        label = "swatch_inner",
    )
    Column(
        modifier = Modifier
            .testTag("theme_seed_${themeColor.name.lowercase()}")
            // Apagadas pero NO desactivadas. El lienzo las deshabilita mientras el color del
            // fondo de pantalla está encendido, y así la regla de AND-730 —«elegir una paleta ES
            // la intención de usarla, así que apaga el color dinámico»— no se podía disparar
            // nunca: el usuario veía nueve paletas muertas y ninguna pista de cómo revivirlas.
            // Atenuadas dicen «ahora mismo no mandan estas»; el toque las devuelve al mando.
            .alpha(if (dimmed) 0.38f else 1f)
            .clip(RoundedCornerShape(20.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier
                .size(72.dp)
                .clip(CircleShape)
                .background(
                    if (selected) {
                        themeColor.primary.copy(alpha = 0.16f)
                    } else {
                        MaterialTheme.colorScheme.surface
                    }
                )
                .border(
                    width = if (selected) 2.dp else 1.dp,
                    color = if (selected) {
                        themeColor.primary
                    } else {
                        MaterialTheme.colorScheme.outlineVariant
                    },
                    shape = CircleShape,
                ),
            contentAlignment = Alignment.Center,
        ) {
            Box(
                modifier = Modifier
                    .size(inner)
                    .clip(shape.asShape())
                    .background(themeColor.primary),
                contentAlignment = Alignment.Center,
            ) {
                if (selected) {
                    Icon(
                        imageVector = Icons.Default.Check,
                        contentDescription = "Selected",
                        modifier = Modifier.size(24.dp),
                        tint = MaterialTheme.colorScheme.surface,
                    )
                }
            }
        }
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = themeColor.name,
            modifier = Modifier.width(78.dp),
            style = MaterialTheme.typography.labelLarge,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            color = if (selected) {
                MaterialTheme.colorScheme.onSurface
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            },
            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
        )
    }
}

/**
 * La pantalla conectada a su ViewModel, que es lo que registra la navegación.
 *
 * Va aparte del composable de arriba a propósito: ése no sabe de Koin ni de estado y se puede
 * pintar en un `@Preview` con cualquier combinación —modo oscuro, paleta elegida, color del fondo
 * de pantalla encendido— sin levantar la app.
 */
@Composable
fun AppThemeRoute(
    viewModel: SettingsViewModel,
    onBackClick: () -> Unit,
) {
    val state by viewModel.state.collectAsState()
    val platformActions = remember { PlatformActionsProvider.getPlatformActions() }
    val isDynamicColorSupported = remember {
        try {
            platformActions.isDynamicColorSupported()
        } catch (e: Exception) {
            false
        }
    }

    AppThemeScreen(
        themeMode = state.themeMode,
        seedColor = state.seedColor,
        useDynamicColors = state.useDynamicColors,
        showDynamicColorsOption = isDynamicColorSupported,
        onThemeModeChanged = viewModel::setThemeMode,
        onSeedColorSelected = viewModel::setSeedColor,
        onDynamicColorsChanged = viewModel::setUseDynamicColors,
        onBackClick = onBackClick,
    )
}
