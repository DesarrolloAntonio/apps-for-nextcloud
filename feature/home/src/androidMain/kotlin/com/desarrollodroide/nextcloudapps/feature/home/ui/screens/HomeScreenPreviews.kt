package com.desarrollodroide.nextcloudapps.feature.home.ui.screens

import androidx.compose.runtime.Composable
import com.desarrollodroide.nextcloudapps.feature.ui.theme.AppTheme
import com.desarrollodroide.nextcloudapps.feature.ui.theme.ScreenSizePreviews
import com.desarrollodroide.nextcloudapps.feature.ui.theme.ThemePreviews

@ThemePreviews
@ScreenSizePreviews
@Composable
private fun HomePreview() {
    AppTheme { HomeScreen(onAppClick = {}, onSettingsClick = {}) }
}
