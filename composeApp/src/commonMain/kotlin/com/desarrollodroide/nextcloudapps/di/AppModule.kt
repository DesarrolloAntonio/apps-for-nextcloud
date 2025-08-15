package com.desarrollodroide.nextcloudapps.di

import com.nextcloud.apps.feature.auth.di.authModule
import org.koin.core.context.startKoin
import org.koin.dsl.KoinAppDeclaration
import org.koin.dsl.module

fun initKoin(appDeclaration: KoinAppDeclaration = {}) = 
    startKoin {
        appDeclaration()
        modules(
            authModule,
            platformModule()
        )
    }

expect fun platformModule(): org.koin.core.module.Module
