package com.desarrollodroide.nextcloudapps.domain.di

import com.desarrollodroide.nextcloudapps.data.di.dataModule
import org.koin.dsl.module

val nextcloudDomainModule = module {
    includes(
        dataModule,
        deckDomainModule
    )
}
