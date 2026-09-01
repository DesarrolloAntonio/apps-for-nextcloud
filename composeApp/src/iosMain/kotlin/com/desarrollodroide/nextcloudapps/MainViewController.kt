package com.desarrollodroide.nextcloudapps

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
