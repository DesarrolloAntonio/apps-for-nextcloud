package com.nextcloud.apps.domain.di

import com.nextcloud.apps.core.data.di.dataModule
import com.nextcloud.apps.domain.usecase.AuthenticateUseCase
import org.koin.dsl.module

val domainModule = module {
    includes(dataModule)

    factory { 
        AuthenticateUseCase(authRepository = get())
    }
}
