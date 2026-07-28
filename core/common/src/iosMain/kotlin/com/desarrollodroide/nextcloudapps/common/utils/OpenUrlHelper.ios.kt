package com.desarrollodroide.nextcloudapps.common.utils

import platform.Foundation.NSURL
import platform.UIKit.UIApplication

actual fun openUrl(url: String) {
    val nsUrl = NSURL.URLWithString(url) ?: return

    // Mismo guard que el actual de Android: solo las URLs web pueden salir de la app.
    // Los enlaces de bookmarks y de artículos son CONTENIDO REMOTO, así que un
    // `javascript:` o un esquema de otra app no puede llegar nunca a openURL.
    val scheme = nsUrl.scheme?.lowercase()
    if (scheme != "http" && scheme != "https") return

    UIApplication.sharedApplication.openURL(nsUrl)
}
