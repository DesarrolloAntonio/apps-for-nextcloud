package com.desarrollodroide.nextcloudapps.common.utils

import android.webkit.CookieManager
import android.webkit.WebStorage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlin.coroutines.resume

actual suspend fun clearWebViewSession() {
    // CookieManager and WebStorage touch the WebView, which is UI: they must run on the main thread.
    withContext(Dispatchers.Main) {
        val cookies = CookieManager.getInstance()
        // Wait for the callback: removeAllCookies is asynchronous, and without waiting the logout could
        // finish (and a new login screen open) while the cookies are still on disk.
        suspendCancellableCoroutine { cont ->
            cookies.removeAllCookies { cont.resume(Unit) }
        }
        cookies.flush()
        // localStorage/sessionStorage of the Nextcloud domain: the login page uses them and they
        // survive cookie removal.
        WebStorage.getInstance().deleteAllData()
    }
}
