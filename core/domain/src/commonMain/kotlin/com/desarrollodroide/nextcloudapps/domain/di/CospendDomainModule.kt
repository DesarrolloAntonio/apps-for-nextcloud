package com.desarrollodroide.nextcloudapps.domain.di

import com.desarrollodroide.nextcloudapps.domain.sync.CospendOfflineModule
import com.desarrollodroide.nextcloudapps.domain.sync.OfflineModule
import com.desarrollodroide.nextcloudapps.domain.usecase.cospend.ManageBillsUseCase
import com.desarrollodroide.nextcloudapps.domain.usecase.cospend.SyncCospendUseCase
import org.koin.core.qualifier.named
import org.koin.dsl.module

val cospendDomainModule = module {
    factory<OfflineModule>(named("cospend")) { CospendOfflineModule(get(), get()) }

    factory { ManageBillsUseCase(get()) }
    factory { SyncCospendUseCase(get()) }
}
