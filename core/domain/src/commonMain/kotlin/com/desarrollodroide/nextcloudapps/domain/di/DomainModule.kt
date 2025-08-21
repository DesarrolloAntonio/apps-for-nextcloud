package com.desarrollodroide.nextcloudapps.domain.di

import com.desarrollodroide.nextcloudapps.domain.usecase.LoginUseCase
import com.desarrollodroide.nextcloudapps.domain.usecase.SessionUseCase
import org.koin.dsl.module

val nextcloudDomainModule = module {
    includes(
        deckDomainModule
    )
    
    factory {
        LoginUseCase(
            authRepository = get()
        )
    }
    
    factory {
        SessionUseCase(
            authRepository = get()
        )
    }
}
