package com.nextcloud.apps.feature.auth.di

import com.nextcloud.apps.domain.di.domainModule
import com.nextcloud.apps.feature.auth.viewmodel.AuthViewModel
import org.koin.dsl.module

val authModule = module {
    includes(domainModule)
    
    factory {
        AuthViewModel(
            authenticateUseCase = get()
        )
    }
}
