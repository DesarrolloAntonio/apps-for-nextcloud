package com.desarrollodroide.nextcloudapps.data

import android.content.Context
import org.koin.mp.KoinPlatform

/** The context the app gave to Koin at startup, for what is created from common code. */
internal fun applicationContext(): Context = KoinPlatform.getKoin().get()
