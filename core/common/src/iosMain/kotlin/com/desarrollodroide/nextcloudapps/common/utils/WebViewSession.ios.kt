package com.desarrollodroide.nextcloudapps.common.utils

import kotlinx.coroutines.suspendCancellableCoroutine
import platform.Foundation.NSDate
import platform.WebKit.WKWebsiteDataStore
import kotlin.coroutines.resume

actual suspend fun clearWebViewSession() {
    // Los mismos tipos que borra Safari al limpiar el historial: cookies, cachés y los
    // almacenamientos locales que usa la página de login de Nextcloud.
    val types = WKWebsiteDataStore.allWebsiteDataTypes()
    // Sin ventana temporal: se borra todo. El interop solo expone el init por
    // `timeIntervalSinceReferenceDate` (referencia = 2001-01-01), así que se usa un valor muy
    // negativo en lugar de `distantPast`, que no está mapeado.
    val since = NSDate(timeIntervalSinceReferenceDate = -3_155_673_600.0) // ~1901

    suspendCancellableCoroutine { cont ->
        WKWebsiteDataStore.defaultDataStore().removeDataOfTypes(types, since) {
            cont.resume(Unit)
        }
    }
}
