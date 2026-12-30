package com.desarrollodroide.nextcloudapps.theme

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import com.desarrollodroide.nextcloudapps.domain.repository.nextcloud.SettingsRepository
import com.desarrollodroide.nextcloudapps.feature.ui.theme.AppTheme
import com.desarrollodroide.nextcloudapps.feature.ui.theme.appColorScheme
import com.desarrollodroide.nextcloudapps.model.ThemeMode
import org.koin.compose.koinInject

/**
 * [AppTheme] as the user wants it in Settings. In order of priority: the colors of the wallpaper, the color they have
 * chosen and, by default, the ones of the app.
 */
@Composable
fun UserTheme(content: @Composable () -> Unit) {
    val settingsRepository: SettingsRepository = koinInject()
    val themeMode by settingsRepository.getThemeMode().collectAsState()
    val useDynamicColors by settingsRepository.getUseDynamicColors().collectAsState()
    val seedColor by settingsRepository.getSeedColor().collectAsState()
    val useBlurEffects by settingsRepository.getUseBlurEffects().collectAsState()

    val isDark = when (themeMode) {
        ThemeMode.DARK -> true
        ThemeMode.LIGHT -> false
        ThemeMode.AUTO -> isSystemInDarkTheme()
    }
    val chosenColor = seedColor
    val colorScheme: ColorScheme = when {
        useDynamicColors -> getDynamicColorScheme(isDark)
        chosenColor != null -> getColorSchemeFromSeed(chosenColor, isDark) ?: appColorScheme(isDark)
        else -> appColorScheme(isDark)
    }

    // `enableEdgeToEdge()` draws the status bar icons according to the SYSTEM theme, not the app's. With the
    // app in dark and the system in light, the time and the battery would be black on a dark background, so
    // they are tied to the app theme here. Only when it changes: a screen with a background of its own sets others.
    val view = LocalView.current
    if (!view.isInEditMode) {
        DisposableEffect(view, isDark) {
            (view.context as? Activity)?.window?.let { window ->
                WindowCompat.getInsetsController(window, view).apply {
                    isAppearanceLightStatusBars = !isDark
                    isAppearanceLightNavigationBars = !isDark
                }
            }
            onDispose {}
        }
    }

    AppTheme(isDark = isDark, colorScheme = colorScheme, hasBlur = useBlurEffects, content = content)
}
