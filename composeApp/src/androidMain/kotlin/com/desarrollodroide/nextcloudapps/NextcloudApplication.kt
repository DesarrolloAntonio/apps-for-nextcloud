package com.desarrollodroide.nextcloudapps

import android.app.Application
import co.touchlab.kermit.Logger
import co.touchlab.kermit.Severity
import com.desarrollodroide.nextcloudapps.data.database.initDatabase
import com.desarrollodroide.nextcloudapps.data.security.initSecureSettings
import com.desarrollodroide.nextcloudapps.feature.settings.platform.PlatformActionsProvider
import com.desarrollodroide.nextcloudapps.di.appModule
import com.desarrollodroide.nextcloudapps.feature.settings.platform.AndroidPlatformActions
import org.koin.android.ext.koin.androidContext
import org.koin.android.ext.koin.androidLogger
import org.koin.core.context.startKoin
import org.koin.core.logger.Level

class NextcloudApplication : Application() {

    override fun onCreate() {
        super.onCreate()

        // En release, sólo errores. Kermit no tenía nivel mínimo y los `logger.d` llegaban al
        // logcat del build publicado con el usuario y el servidor (`AuthRepositoryImpl`) y títulos
        // de tarjetas. Va lo primero: todo lo que se inicializa detrás ya registra.
        Logger.setMinSeverity(if (BuildConfig.DEBUG) Severity.Verbose else Severity.Error)

        // Initialize Room database with application context
        initDatabase(this)

        // Initialize secure settings with application context
        initSecureSettings(this)

        PlatformActionsProvider.setPlatformActions(AndroidPlatformActions(this))

        startKoin {
            // A21: don't dump the DI graph to Logcat in release builds
            androidLogger(if (BuildConfig.DEBUG) Level.INFO else Level.NONE)
            androidContext(applicationContext)
            modules(appModule)
        }
    }
}
