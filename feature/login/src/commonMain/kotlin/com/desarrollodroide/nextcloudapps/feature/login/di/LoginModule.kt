package com.desarrollodroide.nextcloudapps.feature.login.di

import com.desarrollodroide.nextcloudapps.feature.login.viewmodel.LoginViewModel
import org.koin.core.module.dsl.viewModel
import org.koin.dsl.module

val loginModule = module {
    // `viewModel`, not `factory`: with `factory` every rotation created a new instance and the
    // form (URL, username, password, "remember me") was lost. Registered this way it lives in the
    // ViewModelStore and survives the Activity being recreated.
    viewModel {
        LoginViewModel(
            loginUseCase = get(),
            sessionUseCase = get()
        )
    }
}
