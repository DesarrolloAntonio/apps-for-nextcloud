package com.desarrollodroide.nextcloudapps

import co.touchlab.kermit.Logger
import co.touchlab.kermit.Severity
import com.desarrollodroide.nextcloudapps.di.IosOfflineMaps
import com.desarrollodroide.nextcloudapps.di.OfflineMapsBridge
import com.desarrollodroide.nextcloudapps.di.appModule
import com.desarrollodroide.nextcloudapps.domain.repository.tripbook.OfflineMaps
import com.desarrollodroide.nextcloudapps.domain.usecase.nextcloud.PlatformAccountData
import kotlin.experimental.ExperimentalNativeApi
import kotlin.native.Platform
import org.koin.core.context.startKoin
import org.koin.dsl.module
import platform.Foundation.NSURLCache

/**
 * Initialize Koin for iOS.
 * Call this once at app startup before accessing any dependencies.
 *
 * @param forgetShareDestinations deletes what the share extension knows of the account. It is in the App Group, which only
 *   Swift handles.
 * @param offlineMaps the maps of the trips that are kept on the device.
 */
@OptIn(ExperimentalNativeApi::class)
fun doInitKoin(forgetShareDestinations: () -> Unit, offlineMaps: OfflineMapsBridge) {
    // In release, errors only, as in `NextcloudApplication` (Android). Otherwise the shared code's `logger.d`
    // calls would reach the system log with the user and the server.
    Logger.setMinSeverity(if (Platform.isDebugBinary) Severity.Verbose else Severity.Error)
    startKoin {
        modules(
            appModule,
            // Every image of the app goes through the shared cache: see `CachedAsyncImage`.
            module {
                single<OfflineMaps> { IosOfflineMaps(offlineMaps) }
                single {
                    PlatformAccountData {
                        NSURLCache.sharedURLCache.removeAllCachedResponses()
                        forgetShareDestinations()
                    }
                }
            }
        )
    }
}
