package com.desarrollodroide.nextcloudapps.feature.maps.ui.screens

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.desarrollodroide.nextcloudapps.feature.maps.viewmodel.MapsViewModel

@Composable
actual fun MapsScreen(
    viewModel: MapsViewModel,
    onBackClick: () -> Unit
) {
    // iOS uses SwiftUI MapKit — this is a placeholder for the Compose fallback
    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.Center
    ) {
        Text("Maps — Use SwiftUI native view")
    }
}
