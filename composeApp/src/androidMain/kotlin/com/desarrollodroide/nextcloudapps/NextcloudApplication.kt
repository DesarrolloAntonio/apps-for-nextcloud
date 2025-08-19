package com.desarrollodroide.nextcloudapps

import android.app.Application
import com.desarrollodroide.nextcloudapps.feature.settings.platform.PlatformActionsProvider
import com.desarrollodroide.nextcloudapps.di.appModule
import com.desarrollodroide.nextcloudapps.feature.settings.platform.AndroidPlatformActions
import org.koin.android.ext.koin.androidContext
import org.koin.android.ext.koin.androidLogger
import org.koin.core.context.startKoin

class NextcloudApplication : Application() {

    override fun onCreate() {
        super.onCreate()

        PlatformActionsProvider.setPlatformActions(AndroidPlatformActions(this))

        startKoin {
            androidLogger()
            androidContext(applicationContext)
            modules(appModule)
        }
    }
}
