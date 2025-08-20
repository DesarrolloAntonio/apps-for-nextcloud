package com.desarrollodroide.nextcloudapps.common.utils

import android.content.Intent
import android.net.Uri
import org.koin.core.component.KoinComponent
import org.koin.core.component.inject
import android.content.Context

actual fun openUrl(url: String) {
    val koinComponent = object : KoinComponent {
        val context: Context by inject()
    }
    
    val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
        flags = Intent.FLAG_ACTIVITY_NEW_TASK
    }
    koinComponent.context.startActivity(intent)
}
