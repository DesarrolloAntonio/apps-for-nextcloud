package com.nextcloud.apps.feature.auth.di

import com.nextcloud.apps.domain.di.nextcloudDomainModule
import com.nextcloud.apps.feature.auth.viewmodel.AuthViewModel
import org.koin.dsl.module

val authModule = module {
    includes(nextcloudDomainModule)
    
//    factory {
//        AuthViewModel(
//            authenticateUseCase = get()
//        )
//    }
}
