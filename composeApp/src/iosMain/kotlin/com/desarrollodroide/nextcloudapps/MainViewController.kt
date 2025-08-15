package com.desarrollodroide.nextcloudapps

import androidx.compose.ui.window.ComposeUIViewController
import com.desarrollodroide.nextcloudapps.di.initKoin

fun MainViewController() = ComposeUIViewController { 
    initKoin()
    App() 
}
