package com.desarrollodroide.nextcloudapps

import androidx.compose.ui.window.ComposeUIViewController
import com.desarrollodroide.nextcloudapps.di.appModule
import org.koin.core.context.startKoin

fun MainViewController() = ComposeUIViewController(
    configure = {
        startKoin {
            modules(appModule)
        }
    }
) { App() }
