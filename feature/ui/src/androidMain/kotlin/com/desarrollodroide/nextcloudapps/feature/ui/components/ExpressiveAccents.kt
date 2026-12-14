package com.desarrollodroide.nextcloudapps.feature.ui.components

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance

/**
 * Accent families from the design canvas.
 *
 * They do not come from the `ColorScheme`: they are brand colors and fixed. The scheme only has
 * three tonal families (primary/secondary/tertiary) and the Home grid needs five tiles that can be
 * told apart — deriving them from the scheme made Notes and "More apps" both end up grey. In
 * light mode the pair is (light background, dark ink) and in dark mode it is inverted, which keeps
 * the contrast without recomputing anything.
 *
 * Note: being fixed, they do **not** follow dynamic color or the seed the user picks in Settings.
 * That is deliberate — the design fixes them — but it is why the tiles do not change color when
 * the rest of the app does.
 */
enum class ExpressiveAccent {
    Coral,
    Gold,
    Sage,
    Sky,
    Lilac,
    Rose,
}

/** Container / content pair of an accent family. */
@Immutable
data class AccentColors(
    val container: Color,
    val onContainer: Color,
)

/**
 * Resolves the accent against the current theme.
 *
 * It looks at the luminance of `surface` instead of `isSystemInDarkTheme()` on purpose: the app
 * has its own `ThemeMode` (AUTO/LIGHT/DARK) in Settings, so asking the system would give the
 * wrong pair as soon as the user forces one of the two.
 */
@Composable
@ReadOnlyComposable
fun ExpressiveAccent.colors(): AccentColors {
    val dark = MaterialTheme.colorScheme.surface.luminance() < 0.5f
    val light = when (this) {
        ExpressiveAccent.Coral -> Color(0xFFFFDBCC) to Color(0xFF7A2F0C)
        ExpressiveAccent.Gold -> Color(0xFFF3E1A7) to Color(0xFF514619)
        ExpressiveAccent.Sage -> Color(0xFFCFE9C6) to Color(0xFF37502F)
        ExpressiveAccent.Sky -> Color(0xFFCFE4F7) to Color(0xFF2C4A63)
        ExpressiveAccent.Lilac -> Color(0xFFE8DCF8) to Color(0xFF453763)
        ExpressiveAccent.Rose -> Color(0xFFFBD8E4) to Color(0xFF6B3550)
    }
    return if (dark) {
        AccentColors(container = light.second, onContainer = light.first)
    } else {
        AccentColors(container = light.first, onContainer = light.second)
    }
}
