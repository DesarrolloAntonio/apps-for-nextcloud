package com.desarrollodroide.nextcloudapps.theme

import android.annotation.SuppressLint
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
 *
 * Esas clases (`color.utilities`) están marcadas como internas de la librería, y Lint da un
 * `RestrictedApi` por cada uso. Se silencia a sabiendas: es la implementación de referencia de
 * Material Color Utilities y no hay otra pública en esa librería. El riesgo es que cambien sin
 * avisar al subir de versión de Material; la salida limpia es una librería pública como
 * MaterialKolor, que queda pendiente.
 */
@SuppressLint("RestrictedApi")
@Composable
fun getColorSchemeFromSeed(seedColor: Int, isDarkTheme: Boolean): ColorScheme? =
    remember(seedColor, isDarkTheme) {
        // contrastLevel 0.0 = contraste estándar. Los niveles medio/alto de Android irían aquí
        // (0.5 / 1.0) el día que se soporten; ver los *Contrast muertos de Color.kt.
        val scheme: DynamicScheme = SchemeTonalSpot(Hct.fromInt(seedColor), isDarkTheme, 0.0)
        val roles = MaterialDynamicColors()

        // Recibe el rol ya elegido y no una lambda `MaterialDynamicColors.() -> …`: Lint no deja
        // suprimir su `RestrictedApi` en la firma de un tipo de función con receptor.
        fun color(role: com.google.android.material.color.utilities.DynamicColor) =
            Color(role.getArgb(scheme))

        if (isDarkTheme) {
            darkColorScheme(
                primary = color(roles.primary()),
                onPrimary = color(roles.onPrimary()),
                primaryContainer = color(roles.primaryContainer()),
                onPrimaryContainer = color(roles.onPrimaryContainer()),
                inversePrimary = color(roles.inversePrimary()),
                secondary = color(roles.secondary()),
                onSecondary = color(roles.onSecondary()),
                secondaryContainer = color(roles.secondaryContainer()),
                onSecondaryContainer = color(roles.onSecondaryContainer()),
                tertiary = color(roles.tertiary()),
                onTertiary = color(roles.onTertiary()),
                tertiaryContainer = color(roles.tertiaryContainer()),
                onTertiaryContainer = color(roles.onTertiaryContainer()),
                background = color(roles.background()),
                onBackground = color(roles.onBackground()),
                surface = color(roles.surface()),
                onSurface = color(roles.onSurface()),
                surfaceVariant = color(roles.surfaceVariant()),
                onSurfaceVariant = color(roles.onSurfaceVariant()),
                surfaceTint = color(roles.surfaceTint()),
                inverseSurface = color(roles.inverseSurface()),
                inverseOnSurface = color(roles.inverseOnSurface()),
                error = color(roles.error()),
                onError = color(roles.onError()),
                errorContainer = color(roles.errorContainer()),
                onErrorContainer = color(roles.onErrorContainer()),
                outline = color(roles.outline()),
                outlineVariant = color(roles.outlineVariant()),
                scrim = color(roles.scrim()),
                surfaceBright = color(roles.surfaceBright()),
                surfaceDim = color(roles.surfaceDim()),
                surfaceContainer = color(roles.surfaceContainer()),
                surfaceContainerHigh = color(roles.surfaceContainerHigh()),
                surfaceContainerHighest = color(roles.surfaceContainerHighest()),
                surfaceContainerLow = color(roles.surfaceContainerLow()),
                surfaceContainerLowest = color(roles.surfaceContainerLowest()),
                primaryFixed = color(roles.primaryFixed()),
                primaryFixedDim = color(roles.primaryFixedDim()),
                onPrimaryFixed = color(roles.onPrimaryFixed()),
                onPrimaryFixedVariant = color(roles.onPrimaryFixedVariant()),
                secondaryFixed = color(roles.secondaryFixed()),
                secondaryFixedDim = color(roles.secondaryFixedDim()),
                onSecondaryFixed = color(roles.onSecondaryFixed()),
                onSecondaryFixedVariant = color(roles.onSecondaryFixedVariant()),
                tertiaryFixed = color(roles.tertiaryFixed()),
                tertiaryFixedDim = color(roles.tertiaryFixedDim()),
                onTertiaryFixed = color(roles.onTertiaryFixed()),
                onTertiaryFixedVariant = color(roles.onTertiaryFixedVariant()),
            )
        } else {
            lightColorScheme(
                primary = color(roles.primary()),
                onPrimary = color(roles.onPrimary()),
                primaryContainer = color(roles.primaryContainer()),
                onPrimaryContainer = color(roles.onPrimaryContainer()),
                inversePrimary = color(roles.inversePrimary()),
                secondary = color(roles.secondary()),
                onSecondary = color(roles.onSecondary()),
                secondaryContainer = color(roles.secondaryContainer()),
                onSecondaryContainer = color(roles.onSecondaryContainer()),
                tertiary = color(roles.tertiary()),
                onTertiary = color(roles.onTertiary()),
                tertiaryContainer = color(roles.tertiaryContainer()),
                onTertiaryContainer = color(roles.onTertiaryContainer()),
                background = color(roles.background()),
                onBackground = color(roles.onBackground()),
                surface = color(roles.surface()),
                onSurface = color(roles.onSurface()),
                surfaceVariant = color(roles.surfaceVariant()),
                onSurfaceVariant = color(roles.onSurfaceVariant()),
                surfaceTint = color(roles.surfaceTint()),
                inverseSurface = color(roles.inverseSurface()),
                inverseOnSurface = color(roles.inverseOnSurface()),
                error = color(roles.error()),
                onError = color(roles.onError()),
                errorContainer = color(roles.errorContainer()),
                onErrorContainer = color(roles.onErrorContainer()),
                outline = color(roles.outline()),
                outlineVariant = color(roles.outlineVariant()),
                scrim = color(roles.scrim()),
                surfaceBright = color(roles.surfaceBright()),
                surfaceDim = color(roles.surfaceDim()),
                surfaceContainer = color(roles.surfaceContainer()),
                surfaceContainerHigh = color(roles.surfaceContainerHigh()),
                surfaceContainerHighest = color(roles.surfaceContainerHighest()),
                surfaceContainerLow = color(roles.surfaceContainerLow()),
                surfaceContainerLowest = color(roles.surfaceContainerLowest()),
                primaryFixed = color(roles.primaryFixed()),
                primaryFixedDim = color(roles.primaryFixedDim()),
                onPrimaryFixed = color(roles.onPrimaryFixed()),
                onPrimaryFixedVariant = color(roles.onPrimaryFixedVariant()),
                secondaryFixed = color(roles.secondaryFixed()),
                secondaryFixedDim = color(roles.secondaryFixedDim()),
                onSecondaryFixed = color(roles.onSecondaryFixed()),
                onSecondaryFixedVariant = color(roles.onSecondaryFixedVariant()),
                tertiaryFixed = color(roles.tertiaryFixed()),
                tertiaryFixedDim = color(roles.tertiaryFixedDim()),
                onTertiaryFixed = color(roles.onTertiaryFixed()),
                onTertiaryFixedVariant = color(roles.onTertiaryFixedVariant()),
            )
        }
    }
