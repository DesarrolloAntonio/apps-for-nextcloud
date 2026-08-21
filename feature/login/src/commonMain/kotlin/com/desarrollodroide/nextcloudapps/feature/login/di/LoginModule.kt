package com.desarrollodroide.nextcloudapps.feature.login.di

import com.desarrollodroide.nextcloudapps.feature.login.viewmodel.LoginViewModel
import org.koin.core.module.dsl.viewModel
import org.koin.dsl.module

val loginModule = module {
    // `viewModel`, no `factory`: con `factory` cada rotación creaba una instancia nueva y el
    // formulario (URL, usuario, contraseña, «remember me») se perdía — ROT-01. Registrado así
    // queda en el ViewModelStore y sobrevive a que la Activity se recree.
    viewModel {
        LoginViewModel(
            loginUseCase = get(),
            sessionUseCase = get()
        )
    }
}
