package com.desarrollodroide.nextcloudapps.feature.news.ui

import androidx.compose.runtime.Composable
import com.desarrollodroide.nextcloudapps.feature.news.ui.adaptive.NewsAdaptiveScreen
import com.desarrollodroide.nextcloudapps.feature.news.viewmodel.NewsViewModel

/**
 * Android implementation of NewsMainScreen.
 * Uses NewsAdaptiveScreen which automatically adapts:
 * - On tablets: Shows list-detail layout with feeds/articles and detail side by side
 * - On phones: Shows full-screen navigation (handled by Material 3 Adaptive)
 */
@Composable
actual fun NewsMainScreen(
    viewModel: NewsViewModel,
    onBackClick: () -> Unit
) {
    NewsAdaptiveScreen(
        viewModel = viewModel,
        onBackClick = onBackClick
    )
}
