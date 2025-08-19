package com.desarrollodroide.nextcloudapps.feature.login.di

import com.desarrollodroide.nextcloudapps.domain.di.deckDomainModule
import com.desarrollodroide.nextcloudapps.feature.login.viewmodel.LoginViewModel
import org.koin.core.module.dsl.factoryOf
import org.koin.dsl.module

val loginModule = module {
    //includes(deckDomainModule)
    factory {
        LoginViewModel(
            authenticateUseCase = get(),
        )
    }
}