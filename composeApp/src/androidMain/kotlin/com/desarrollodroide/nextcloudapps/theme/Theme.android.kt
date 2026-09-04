package com.desarrollodroide.nextcloudapps.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import com.google.android.material.color.utilities.DynamicScheme
import com.google.android.material.color.utilities.Hct
import com.google.android.material.color.utilities.MaterialDynamicColors
import com.google.android.material.color.utilities.SchemeTonalSpot

@Composable
fun getDynamicColorScheme(isDarkTheme: Boolean): ColorScheme? {
    return if (isDynamicColorSupported) {
        val context = LocalContext.current
        if (isDarkTheme) {
            dynamicDarkColorScheme(context)
        } else {
            dynamicLightColorScheme(context)
        }
    } else {
        null
    }
}

/**
 * Genera el esquema completo a partir de la semilla que el usuario elija en la paleta de Ajustes.
 *
 * Usa `SchemeTonalSpot` + `MaterialDynamicColors`, no la clase `Scheme` de antes. `Scheme` es la
 * API de 2021 y **no conoce la familia `surfaceContainer`**: sus 26 roles se quedaban cortos y los
 * que faltaban —`surfaceContainer`, `…Low(est)`, `…High(est)`, `surfaceDim`, `surfaceBright`,
 * `scrim`, `surfaceTint`— los rellenaba `lightColorScheme()` con **sus valores por defecto**, que
 * son los neutros violáceos de la paleta base de M3. Resultado: elegir "Ocean" te dejaba tarjetas,
 * hojas y barras de navegación tirando a lila, porque esos componentes se pintan precisamente con
 * `surfaceContainer*`. Y era silencioso: cada rol por separado parecía razonable.
 *
 * `MaterialDynamicColors` es la API con la que Google generó los tokens de M3 a partir de 2023 y
 * sale de la misma librería que ya se usaba (`com.google.android.material`), sin dependencia nueva.
 */
@Composable
fun getColorSchemeFromSeed(seedColor: Int, isDarkTheme: Boolean): ColorScheme? =
    remember(seedColor, isDarkTheme) {
        // contrastLevel 0.0 = contraste estándar. Los niveles medio/alto de Android irían aquí
        // (0.5 / 1.0) el día que se soporten; ver los *Contrast muertos de Color.kt.
        val scheme: DynamicScheme = SchemeTonalSpot(Hct.fromInt(seedColor), isDarkTheme, 0.0)
        val roles = MaterialDynamicColors()

        fun color(pick: MaterialDynamicColors.() -> com.google.android.material.color.utilities.DynamicColor) =
            Color(roles.pick().getArgb(scheme))

        if (isDarkTheme) {
            darkColorScheme(
                primary = color { primary() },
                onPrimary = color { onPrimary() },
                primaryContainer = color { primaryContainer() },
                onPrimaryContainer = color { onPrimaryContainer() },
                inversePrimary = color { inversePrimary() },
                secondary = color { secondary() },
                onSecondary = color { onSecondary() },
                secondaryContainer = color { secondaryContainer() },
                onSecondaryContainer = color { onSecondaryContainer() },
                tertiary = color { tertiary() },
                onTertiary = color { onTertiary() },
                tertiaryContainer = color { tertiaryContainer() },
                onTertiaryContainer = color { onTertiaryContainer() },
                background = color { background() },
                onBackground = color { onBackground() },
                surface = color { surface() },
                onSurface = color { onSurface() },
                surfaceVariant = color { surfaceVariant() },
                onSurfaceVariant = color { onSurfaceVariant() },
                surfaceTint = color { surfaceTint() },
                inverseSurface = color { inverseSurface() },
                inverseOnSurface = color { inverseOnSurface() },
                error = color { error() },
                onError = color { onError() },
                errorContainer = color { errorContainer() },
                onErrorContainer = color { onErrorContainer() },
                outline = color { outline() },
                outlineVariant = color { outlineVariant() },
                scrim = color { scrim() },
                surfaceBright = color { surfaceBright() },
                surfaceDim = color { surfaceDim() },
                surfaceContainer = color { surfaceContainer() },
                surfaceContainerHigh = color { surfaceContainerHigh() },
                surfaceContainerHighest = color { surfaceContainerHighest() },
                surfaceContainerLow = color { surfaceContainerLow() },
                surfaceContainerLowest = color { surfaceContainerLowest() },
                primaryFixed = color { primaryFixed() },
                primaryFixedDim = color { primaryFixedDim() },
                onPrimaryFixed = color { onPrimaryFixed() },
                onPrimaryFixedVariant = color { onPrimaryFixedVariant() },
                secondaryFixed = color { secondaryFixed() },
                secondaryFixedDim = color { secondaryFixedDim() },
                onSecondaryFixed = color { onSecondaryFixed() },
                onSecondaryFixedVariant = color { onSecondaryFixedVariant() },
                tertiaryFixed = color { tertiaryFixed() },
                tertiaryFixedDim = color { tertiaryFixedDim() },
                onTertiaryFixed = color { onTertiaryFixed() },
                onTertiaryFixedVariant = color { onTertiaryFixedVariant() },
            )
        } else {
            lightColorScheme(
                primary = color { primary() },
                onPrimary = color { onPrimary() },
                primaryContainer = color { primaryContainer() },
                onPrimaryContainer = color { onPrimaryContainer() },
                inversePrimary = color { inversePrimary() },
                secondary = color { secondary() },
                onSecondary = color { onSecondary() },
                secondaryContainer = color { secondaryContainer() },
                onSecondaryContainer = color { onSecondaryContainer() },
                tertiary = color { tertiary() },
                onTertiary = color { onTertiary() },
                tertiaryContainer = color { tertiaryContainer() },
                onTertiaryContainer = color { onTertiaryContainer() },
                background = color { background() },
                onBackground = color { onBackground() },
                surface = color { surface() },
                onSurface = color { onSurface() },
                surfaceVariant = color { surfaceVariant() },
                onSurfaceVariant = color { onSurfaceVariant() },
                surfaceTint = color { surfaceTint() },
                inverseSurface = color { inverseSurface() },
                inverseOnSurface = color { inverseOnSurface() },
                error = color { error() },
                onError = color { onError() },
                errorContainer = color { errorContainer() },
                onErrorContainer = color { onErrorContainer() },
                outline = color { outline() },
                outlineVariant = color { outlineVariant() },
                scrim = color { scrim() },
                surfaceBright = color { surfaceBright() },
                surfaceDim = color { surfaceDim() },
                surfaceContainer = color { surfaceContainer() },
                surfaceContainerHigh = color { surfaceContainerHigh() },
                surfaceContainerHighest = color { surfaceContainerHighest() },
                surfaceContainerLow = color { surfaceContainerLow() },
                surfaceContainerLowest = color { surfaceContainerLowest() },
                primaryFixed = color { primaryFixed() },
                primaryFixedDim = color { primaryFixedDim() },
                onPrimaryFixed = color { onPrimaryFixed() },
                onPrimaryFixedVariant = color { onPrimaryFixedVariant() },
                secondaryFixed = color { secondaryFixed() },
                secondaryFixedDim = color { secondaryFixedDim() },
                onSecondaryFixed = color { onSecondaryFixed() },
                onSecondaryFixedVariant = color { onSecondaryFixedVariant() },
                tertiaryFixed = color { tertiaryFixed() },
                tertiaryFixedDim = color { tertiaryFixedDim() },
                onTertiaryFixed = color { onTertiaryFixed() },
                onTertiaryFixedVariant = color { onTertiaryFixedVariant() },
            )
        }
    }
