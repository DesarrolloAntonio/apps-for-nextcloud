package com.desarrollodroide.nextcloudapps.feature.ui.components

import android.content.Context
import android.content.Intent
import android.net.Uri

/** Without an app for it there is nothing to open, and nothing breaks. */
fun Context.openOutside(uri: Uri) {
    runCatching { startActivity(Intent(Intent.ACTION_VIEW, uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
}
