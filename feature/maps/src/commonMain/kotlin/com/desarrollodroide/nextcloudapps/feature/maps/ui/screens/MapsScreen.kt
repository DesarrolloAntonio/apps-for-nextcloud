package com.desarrollodroide.nextcloudapps.feature.maps.ui.screens

import androidx.compose.runtime.Composable
import com.desarrollodroide.nextcloudapps.feature.maps.viewmodel.MapsViewModel

@Composable
expect fun MapsScreen(
    viewModel: MapsViewModel,
    onBackClick: () -> Unit
)
