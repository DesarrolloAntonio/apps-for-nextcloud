package com.desarrollodroide.nextcloudapps.domain.di

import com.desarrollodroide.nextcloudapps.domain.usecase.AuthenticateUseCase
import org.koin.core.module.dsl.factoryOf
import org.koin.dsl.module

val deckDomainModule = module {
    // Use Cases
//    factory { GetBoardsUseCase(get()) }
//    factory { CreateBoardUseCase(get()) }
//    factory { ManageCardsUseCase(get()) }
//    factory { ManageStacksUseCase(get()) }
    factoryOf(::AuthenticateUseCase)

}
