package com.desarrollodroide.nextcloudapps.feature.login.ui.components

import android.app.Activity
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat

/**
 * White icons in the bars of the system while it is on screen, whatever the theme is: for a screen with a dark
 * background of its own. When it goes, the ones of the theme come back.
 */
@Composable
internal fun LightSystemBarIcons() {
    val view = LocalView.current
    if (view.isInEditMode) return
    // Again with each theme: it sets its own icons when it changes.
    DisposableEffect(view, MaterialTheme.colorScheme) {
        val window = (view.context as? Activity)?.window ?: return@DisposableEffect onDispose {}
        val bars = WindowCompat.getInsetsController(window, view)
        val statusBarOfTheme = bars.isAppearanceLightStatusBars
        val navigationBarOfTheme = bars.isAppearanceLightNavigationBars
        // "Light" is said of the bar, so its icons are dark.
        bars.isAppearanceLightStatusBars = false
        bars.isAppearanceLightNavigationBars = false
        onDispose {
            bars.isAppearanceLightStatusBars = statusBarOfTheme
            bars.isAppearanceLightNavigationBars = navigationBarOfTheme
        }
    }
}
