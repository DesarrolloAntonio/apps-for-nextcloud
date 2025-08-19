package com.desarrollodroide.nextcloudapps.domain.di

//import com.desarrollodroide.nextcloudapps.domain.usecase.AuthenticateUseCase
import org.koin.dsl.module

val nextcloudDomainModule = module {
    includes(deckDomainModule)

//    factory {
//        AuthenticateUseCase(authRepository = get())
//    }
}
