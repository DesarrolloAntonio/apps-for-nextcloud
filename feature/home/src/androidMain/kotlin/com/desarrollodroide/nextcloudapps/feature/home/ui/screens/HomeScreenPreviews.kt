package com.desarrollodroide.nextcloudapps.feature.home.ui.screens

import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Devices
import androidx.compose.ui.tooling.preview.Preview

// ============== TABLET PREVIEWS ==============

@OptIn(ExperimentalMaterial3Api::class)
@Preview(name = "Tablet 7\"", device = "spec:width=600dp,height=1024dp,dpi=160")
@Composable
private fun HomeScreenPreviewTablet7() {
    MaterialTheme {
        HomeScreen(
            onAppClick = {},
            onSettingsClick = {}
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Preview(name = "Tablet 10\"", device = "spec:width=800dp,height=1280dp,dpi=160")
@Composable
private fun HomeScreenPreviewTablet10() {
    MaterialTheme {
        HomeScreen(
            onAppClick = {},
            onSettingsClick = {}
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Preview(name = "Tablet 10\" Landscape", device = "spec:width=1280dp,height=800dp,dpi=160")
@Composable
private fun HomeScreenPreviewTablet10Landscape() {
    MaterialTheme {
        HomeScreen(
            onAppClick = {},
            onSettingsClick = {}
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Preview(name = "Pixel Tablet", device = Devices.PIXEL_TABLET)
@Composable
private fun HomeScreenPreviewPixelTablet() {
    MaterialTheme {
        HomeScreen(
            onAppClick = {},
            onSettingsClick = {}
        )
    }
}

// ============== PHONE PREVIEWS ==============

@OptIn(ExperimentalMaterial3Api::class)
@Preview(name = "Phone", device = Devices.PIXEL_7)
@Composable
private fun HomeScreenPreviewPhone() {
    MaterialTheme {
        HomeScreen(
            onAppClick = {},
            onSettingsClick = {}
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Preview(name = "Small Phone", device = "spec:width=320dp,height=480dp,dpi=160")
@Composable
private fun HomeScreenPreviewSmallPhone() {
    MaterialTheme {
        HomeScreen(
            onAppClick = {},
            onSettingsClick = {}
        )
    }
}
