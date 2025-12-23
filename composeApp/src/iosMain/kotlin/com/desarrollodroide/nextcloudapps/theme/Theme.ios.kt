package com.desarrollodroide.nextcloudapps.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.runtime.Composable

@Composable
actual fun getDynamicColorScheme(isDarkTheme: Boolean): ColorScheme? {
    // iOS doesn't support dynamic color schemes
    return null
}

@Composable
actual fun getColorSchemeFromSeed(seedColor: Int, isDarkTheme: Boolean): ColorScheme? {
    // iOS doesn't have Material color utilities for seed-based theme generation
    // The app will fall back to the default theme colors
    return null
}