package com.desarrollodroide.nextcloudapps.feature.settings.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.dp

/**
 * Represents a theme color palette with primary, secondary, and tertiary colors
 */
data class ThemeColor(
    val name: String,
    val primary: Color,
    val secondary: Color,
    val tertiary: Color,
    /**
     * La paleta propia de la app, la del diseño. A diferencia de los demás presets **no es una
     * semilla**: se selecciona poniendo `seedColor` a `null` y entonces `AppTheme` usa
     * `lightScheme`/`darkScheme` tal cual, con los hex exactos del lienzo. Sembrar `#9B4521` en
     * su lugar daría un terracota parecido pero recalculado por HCT, no el del diseño.
     */
    val isAppDefault: Boolean = false
) {
    /** Lo que hay que guardar en ajustes para que esta paleta esté activa. */
    val seed: Int? get() = if (isAppDefault) null else primary.toArgb()
}

/**
 * Paletas predefinidas: 9 semillas repartidas **cada 40° de tono**, empezando por el 48° de
 * Terracotta.
 *
 * El reparto no es estético, es funcional. Con `SchemeTonalSpot` —la variante que usa
 * `getColorSchemeFromSeed`— el croma y la luminosidad de la semilla se descartan casi por
 * completo: todos los roles se recolocan en tonos fijos y con croma bajado. Lo único que
 * sobrevive intacto de la semilla es **el tono**, así que dos semillas con tonos parecidos dan
 * dos temas que el usuario no distingue por mucho que los hex se vean distintos en el círculo.
 *
 * La lista anterior eran los nueve "500" de la paleta de Material Design de 2014, y medida en
 * tono estaba muy mal repartida: cuatro apelotonadas entre 12° y 68° (Rose/Crimson/Mocha/Orange,
 * con sólo 10° entre Crimson y Mocha), **97° sin nada entre el verde y el azul** —ni un turquesa
 * ni un cian— y Mocha y Slate con croma 19 y 13, tan grises que TonalSpot las dejaba casi
 * idénticas.
 *
 * Terracotta va primera y es la propia de la app; las otras ocho se generaron en CIELAB a
 * luminosidad fija (55 el círculo principal, 78 los dos acompañantes) bajando el croma hasta
 * entrar en sRGB, que es por qué los cianes salen menos vivos: ese tono no da para más.
 */
val ThemeColors = listOf(
    ThemeColor("Terracotta", Color(0xFF9B4521), Color(0xFF77574A), Color(0xFF6A5D2F), isAppDefault = true),
    ThemeColor("Olive", Color(0xFFA08002), Color(0xFFDBBE7A), Color(0xFF8DD09A)),
    ThemeColor("Emerald", Color(0xFF499500), Color(0xFFA9CC88), Color(0xFF53D4C9)),
    ThemeColor("Jade", Color(0xFF059673), Color(0xFF70D3B1), Color(0xFF47D0F4)),
    ThemeColor("Cyan", Color(0xFF13919C), Color(0xFF40D3E1), Color(0xFF96C4FE)),
    ThemeColor("Ocean", Color(0xFF038DBE), Color(0xFF6ECBFE), Color(0xFFD2B4F9)),
    ThemeColor("Indigo", Color(0xFF377EFF), Color(0xFFB3BDFE), Color(0xFFFDA7D1)),
    ThemeColor("Violet", Color(0xFFCC51CA), Color(0xFFEBADE7), Color(0xFFFFABA5)),
    ThemeColor("Rose", Color(0xFFF43375), Color(0xFFFFA9B9), Color(0xFFEFB680)),
)

/**
 * A grid selector for choosing theme colors.
 *
 * @param dynamicColorsActive cuando el usuario tiene "Wallpaper Colors" activado, la paleta elegida
 *   NO está en uso — el esquema sale del fondo de pantalla. En ese caso ningún color se marca como
 *   seleccionado (ver AND-730).
 */
@Composable
fun ThemeSelector(
    currentSeedColor: Int?,
    onColorSelected: (Int?) -> Unit,
    modifier: Modifier = Modifier,
    dynamicColorsActive: Boolean = false
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Grid of 3 columns
        ThemeColors.chunked(3).forEach { rowColors ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                rowColors.forEach { themeColor ->
                    val seed = themeColor.seed
                    val isSelected = !dynamicColorsActive && currentSeedColor == seed

                    ColorPaletteButton(
                        themeColor = themeColor,
                        isSelected = isSelected,
                        onClick = { onColorSelected(seed) },
                        modifier = Modifier.weight(1f)
                    )
                }
                // Fill empty spaces if row is not complete
                repeat(3 - rowColors.size) {
                    Spacer(modifier = Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun ColorPaletteButton(
    themeColor: ThemeColor,
    isSelected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val borderWidth by animateDpAsState(
        targetValue = if (isSelected) 2.5.dp else 1.dp,
        animationSpec = tween(200),
        label = "border"
    )

    val borderColor by animateColorAsState(
        targetValue = if (isSelected)
            MaterialTheme.colorScheme.primary
        else
            MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
        animationSpec = tween(200),
        label = "borderColor"
    )

    val cornerRadius = 12.dp
    val innerCornerRadius = 8.dp

    Box(
        modifier = modifier
            .aspectRatio(1f)
            .clip(RoundedCornerShape(cornerRadius))
            .border(
                width = borderWidth,
                color = borderColor,
                shape = RoundedCornerShape(cornerRadius)
            )
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .clickable(onClick = onClick)
            .padding(6.dp)
    ) {
        // Color container with rounded corners
        Column(
            modifier = Modifier
                .fillMaxSize()
                .clip(RoundedCornerShape(innerCornerRadius))
        ) {
            // Primary on top (takes more space)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1.5f)
                    .background(themeColor.primary)
            )
            // Bottom row with secondary and tertiary
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
            ) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .background(themeColor.secondary)
                )
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .background(themeColor.tertiary)
                )
            }
        }

        // Check indicator
        if (isSelected) {
            Box(
                modifier = Modifier
                    .align(Alignment.Center)
                    .size(26.dp)
                    .clip(CircleShape)
                    .background(Color.White),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.Check,
                    contentDescription = "Selected",
                    tint = themeColor.primary,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}
