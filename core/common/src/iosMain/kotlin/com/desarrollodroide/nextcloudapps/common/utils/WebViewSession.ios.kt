package com.desarrollodroide.nextcloudapps.common.utils

import kotlinx.coroutines.suspendCancellableCoroutine
import platform.Foundation.NSDate
import platform.WebKit.WKWebsiteDataStore
import kotlin.coroutines.resume

actual suspend fun clearWebViewSession() {
    // The same types Safari clears when it wipes history: cookies, caches and the local
    // storage the Nextcloud login page uses.
    val types = WKWebsiteDataStore.allWebsiteDataTypes()
    // No time window: everything is removed. The interop only exposes the initializer taking
    // `timeIntervalSinceReferenceDate` (reference = 2001-01-01), so a very negative value is used
    // instead of `distantPast`, which is not mapped.
    val since = NSDate(timeIntervalSinceReferenceDate = -3_155_673_600.0) // ~1901

    suspendCancellableCoroutine { cont ->
        WKWebsiteDataStore.defaultDataStore().removeDataOfTypes(types, since) {
            cont.resume(Unit)
        }
    }
}
