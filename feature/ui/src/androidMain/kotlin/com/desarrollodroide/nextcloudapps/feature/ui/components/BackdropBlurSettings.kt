package com.desarrollodroide.nextcloudapps.feature.ui.components

import androidx.compose.runtime.staticCompositionLocalOf

/**
 * Whether the user wants the background blur on the bars.
 *
 * It goes through a `CompositionLocal` and not a parameter so as not to touch the dozen places
 * that call `rememberBackdropBlurState()`; the app root provides it, reading the setting. On by
 * default, as it was before the switch existed.
 */
val LocalBackdropBlurEnabled = staticCompositionLocalOf { true }
