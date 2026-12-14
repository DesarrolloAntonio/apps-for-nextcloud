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
 * Builds the full color scheme from the seed the user picks in the Settings palette.
 *
 * It uses `SchemeTonalSpot` + `MaterialDynamicColors`, not the old `Scheme` class. `Scheme` is the
 * 2021 API and **does not know the `surfaceContainer` family**: its 26 roles fell short, and the
 * missing ones (`surfaceContainer`, `…Low(est)`, `…High(est)`, `surfaceDim`, `surfaceBright`,
 * `scrim`, `surfaceTint`) were filled in by `lightColorScheme()` with **its default values**, which
 * are the purplish neutrals of the base M3 palette. As a result, picking "Ocean" left cards,
 * sheets and navigation bars leaning lilac, because those components are painted precisely with
 * `surfaceContainer*`. And it was silent: each role looked reasonable on its own.
 *
 * `MaterialDynamicColors` is the API Google has used to generate the M3 tokens since 2023, and it
 * comes from the same library already in use (`com.google.android.material`), so no new dependency.
 *
 * Those classes (`color.utilities`) are marked as internal to the library, and Lint reports a
 * `RestrictedApi` for every use. It is suppressed knowingly: this is the reference implementation
 * of Material Color Utilities and the library has no other public one. The risk is that they change
 * without notice when Material is upgraded; the clean way out is a public library such as
 * MaterialKolor, which is still pending.
 */
@SuppressLint("RestrictedApi")
@Composable
fun getColorSchemeFromSeed(seedColor: Int, isDarkTheme: Boolean): ColorScheme? =
    remember(seedColor, isDarkTheme) {
        // contrastLevel 0.0 = standard contrast. Android's medium/high levels would go here
        // (0.5 / 1.0) the day they are supported; see the unused *Contrast values in Color.kt.
        val scheme: DynamicScheme = SchemeTonalSpot(Hct.fromInt(seedColor), isDarkTheme, 0.0)
        val roles = MaterialDynamicColors()

        // It takes the already chosen role and not a `MaterialDynamicColors.() -> …` lambda: Lint
        // won't let you suppress its `RestrictedApi` on the signature of a function type with a
        // receiver.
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
