package com.desarrollodroide.nextcloudapps.feature.news.ui

import androidx.compose.runtime.Composable
import com.desarrollodroide.nextcloudapps.feature.news.viewmodel.NewsViewModel

@Composable
expect fun NewsMainScreen(
    viewModel: NewsViewModel,
    onBackClick: () -> Unit
)
