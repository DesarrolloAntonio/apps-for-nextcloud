package com.desarrollodroide.nextcloudapps.feature.login.di

import com.desarrollodroide.nextcloudapps.feature.login.viewmodel.LoginViewModel
import org.koin.dsl.module

val loginModule = module {
    factory {
        LoginViewModel(
            loginUseCase = get(),
            sessionUseCase = get()
        )
    }
}
