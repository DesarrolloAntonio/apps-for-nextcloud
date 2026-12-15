package com.desarrollodroide.nextcloudapps.feature.ui.components

import androidx.compose.runtime.staticCompositionLocalOf

/**
 * Whether the user wants the background blur on the bars.
 *
 * It goes through a `CompositionLocal` and not a parameter so that the screens that call `rememberBackdropBlurState()`
 * do not have to pass it; the app root provides it, reading the setting.
 */
val LocalBackdropBlurEnabled = staticCompositionLocalOf { true }
