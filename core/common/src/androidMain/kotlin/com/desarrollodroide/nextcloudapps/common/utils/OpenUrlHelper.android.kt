package com.desarrollodroide.nextcloudapps.common.utils

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import androidx.core.net.toUri
import org.koin.core.component.KoinComponent
import org.koin.core.component.inject

actual fun openUrl(url: String) {
    val koinComponent = object : KoinComponent {
        val context: Context by inject()
    }

    // Only web URLs may leave the app (M24): bookmark/article URLs come from
    // remote content, so javascript:/file:/intent: schemes must never reach
    // startActivity.
    val uri = url.toUri()
    val scheme = uri.scheme?.lowercase()
    if (scheme != "http" && scheme != "https") return

    val intent = Intent(Intent.ACTION_VIEW, uri).apply {
        flags = Intent.FLAG_ACTIVITY_NEW_TASK
    }
    try {
        koinComponent.context.startActivity(intent)
    } catch (e: ActivityNotFoundException) {
        // No browser installed (M23) — ignoring the tap beats crashing the app.
    }
}
