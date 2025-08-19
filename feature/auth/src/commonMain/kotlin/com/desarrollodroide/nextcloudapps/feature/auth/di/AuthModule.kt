package com.desarrollodroide.nextcloudapps.feature.auth.di

import com.desarrollodroide.nextcloudapps.domain.di.nextcloudDomainModule
import org.koin.dsl.module

val authModule = module {
    includes(nextcloudDomainModule)
    
//    factory {
//        AuthViewModel(
//            authenticateUseCase = get()
//        )
//    }
}
