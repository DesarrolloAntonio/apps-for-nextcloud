package com.desarrollodroide.nextcloudapps.feature.login.di

import com.desarrollodroide.nextcloudapps.feature.login.viewmodel.LoginViewModel
import org.koin.core.module.dsl.viewModel
import org.koin.dsl.module

val loginFeatureModule = module {
    // `viewModel`, not `factory`: with `factory` every rotation would create a new instance and the form (URL,
    // username, password, "remember me") would be lost.
    viewModel {
        LoginViewModel(
            loginUseCase = get(),
            sessionUseCase = get()
        )
    }
}
