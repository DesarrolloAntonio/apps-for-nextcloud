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
    // En release, sólo errores: lo mismo que en `NextcloudApplication` (Android). Sin esto los
    // `logger.d` del código compartido llegaban al log del sistema con el usuario y el servidor.
    Logger.setMinSeverity(if (Platform.isDebugBinary) Severity.Verbose else Severity.Error)
    startKoin {
        modules(appModule)
    }
}
