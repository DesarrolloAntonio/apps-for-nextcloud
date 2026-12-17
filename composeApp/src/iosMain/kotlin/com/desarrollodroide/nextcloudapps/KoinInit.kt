package com.desarrollodroide.nextcloudapps

import co.touchlab.kermit.Logger
import co.touchlab.kermit.Severity
import com.desarrollodroide.nextcloudapps.di.appModule
import com.desarrollodroide.nextcloudapps.domain.usecase.nextcloud.ImageCache
import kotlin.experimental.ExperimentalNativeApi
import kotlin.native.Platform
import org.koin.core.context.startKoin
import org.koin.dsl.module
import platform.Foundation.NSURLCache

/**
 * Initialize Koin for iOS.
 * Call this once at app startup before accessing any dependencies.
 */
@OptIn(ExperimentalNativeApi::class)
fun doInitKoin() {
    // In release, errors only, as in `NextcloudApplication` (Android). Otherwise the shared code's `logger.d`
    // calls would reach the system log with the user and the server.
    Logger.setMinSeverity(if (Platform.isDebugBinary) Severity.Verbose else Severity.Error)
    startKoin {
        modules(
            appModule,
            // Every image of the app goes through the shared cache: see `CachedAsyncImage`.
            module { single { ImageCache { NSURLCache.sharedURLCache.removeAllCachedResponses() } } }
        )
    }
}
