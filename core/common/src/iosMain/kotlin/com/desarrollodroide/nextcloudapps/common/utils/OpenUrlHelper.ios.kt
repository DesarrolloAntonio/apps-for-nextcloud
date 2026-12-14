package com.desarrollodroide.nextcloudapps.common.utils

import platform.Foundation.NSURL
import platform.UIKit.UIApplication

actual fun openUrl(url: String) {
    val nsUrl = NSURL.URLWithString(url) ?: return

    // Same guard as on Android: only web URLs may leave the app.
    // Bookmark and article links are REMOTE CONTENT, so a `javascript:` URL or another app's
    // scheme must never reach openURL.
    val scheme = nsUrl.scheme?.lowercase()
    if (scheme != "http" && scheme != "https") return

    UIApplication.sharedApplication.openURL(nsUrl)
}
