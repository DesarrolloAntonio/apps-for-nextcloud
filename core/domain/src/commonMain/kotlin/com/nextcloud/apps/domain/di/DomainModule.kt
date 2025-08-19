package com.nextcloud.apps.domain.di

//import com.nextcloud.apps.domain.usecase.AuthenticateUseCase
import org.koin.dsl.module

val nextcloudDomainModule = module {
    includes(deckDomainModule)

//    factory {
//        AuthenticateUseCase(authRepository = get())
//    }
}
