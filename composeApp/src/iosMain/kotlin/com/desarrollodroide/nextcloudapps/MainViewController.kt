package com.desarrollodroide.nextcloudapps

import co.touchlab.kermit.Logger
import co.touchlab.kermit.Severity
import com.desarrollodroide.nextcloudapps.di.appModule
import kotlin.experimental.ExperimentalNativeApi
import kotlin.native.Platform
import org.koin.core.context.startKoin

/**
 * Initialize Koin for iOS.
 * Call this once at app startup before accessing any dependencies.
 */
@OptIn(ExperimentalNativeApi::class)
fun doInitKoin() {
    // In release, errors only: same as in `NextcloudApplication` (Android). Without this, the
    // shared code's `logger.d` calls reached the system log with the user and the server.
    Logger.setMinSeverity(if (Platform.isDebugBinary) Severity.Verbose else Severity.Error)
    startKoin {
        modules(appModule)
    }
}
