package com.desarrollodroide.nextcloudapps.feature.settings.ui.components

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb

/**
 * Represents a theme color palette with primary, secondary, and tertiary colors
 */
data class ThemeColor(
    val name: String,
    val primary: Color,
    val secondary: Color,
    val tertiary: Color,
    /**
     * The app's own palette, the one from the design. Unlike the other presets it is **not a
     * seed**: it is selected by setting `seedColor` to `null`, and then `AppTheme` uses
     * `lightScheme`/`darkScheme` as they are, with the exact hex values of the design. Seeding
     * `#9B4521` instead would give a similar terracotta but recomputed by HCT, not the designed one.
     */
    val isAppDefault: Boolean = false
) {
    /** What has to be stored in the settings for this palette to be active. */
    val seed: Int? get() = if (isAppDefault) null else primary.toArgb()
}

/**
 * Predefined palettes: 9 seeds spread **every 40° of hue**, starting at Terracotta's 48°.
 *
 * The spacing is functional, not aesthetic. With `SchemeTonalSpot` — the variant
 * `getColorSchemeFromSeed` uses — the seed's chroma and lightness are almost entirely discarded:
 * every role is moved to fixed tones with reduced chroma. The only thing that survives intact from
 * the seed is **the hue**, so two seeds with similar hues give two themes the user cannot tell
 * apart, however different the hex values look on the color wheel.
 *
 * The previous list was the nine "500" colors of the 2014 Material Design palette, and measured
 * by hue it was badly spread: four bunched between 12° and 68° (Rose/Crimson/Mocha/Orange, with
 * only 10° between Crimson and Mocha), **97° with nothing between green and blue** — no teal or
 * cyan — and Mocha and Slate with chroma 19 and 13, so grey that TonalSpot left them almost
 * identical.
 *
 * Terracotta comes first and is the app's own; the other eight were generated in CIELAB at fixed
 * lightness (55 for the main circle, 78 for the two companions), lowering the chroma until it fit
 * in sRGB, which is why the cyans come out less vivid: that hue cannot go further.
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
