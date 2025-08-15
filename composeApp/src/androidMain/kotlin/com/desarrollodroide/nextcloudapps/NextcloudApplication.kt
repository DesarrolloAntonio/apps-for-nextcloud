package com.desarrollodroide.nextcloudapps

import android.app.Application
import com.desarrollodroide.nextcloudapps.di.initKoin
import org.koin.android.ext.koin.androidContext
import org.koin.android.ext.koin.androidLogger
import org.koin.core.logger.Level

class NextcloudApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        
        initKoin {
            androidLogger(Level.DEBUG)
            androidContext(this@NextcloudApplication)
        }
    }
}
