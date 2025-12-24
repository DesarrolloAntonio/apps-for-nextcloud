package com.desarrollodroide.nextcloudapps

import androidx.compose.ui.window.ComposeUIViewController
import com.desarrollodroide.nextcloudapps.di.appModule
import org.koin.core.context.startKoin

/**
 * Initialize Koin for iOS.
 * Call this once at app startup before accessing any dependencies.
 */
fun doInitKoin() {
    startKoin {
        modules(appModule)
    }
}

/**
 * Legacy Compose UI entry point.
 * This is kept for compatibility but will be removed when SwiftUI migration is complete.
 */
fun MainViewController() = ComposeUIViewController { App() }
