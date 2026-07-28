package com.desarrollodroide.nextcloudapps.common.utils

import android.webkit.CookieManager
import android.webkit.WebStorage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlin.coroutines.resume

actual suspend fun clearWebViewSession() {
    // CookieManager y WebStorage tocan el WebView, que es UI: hay que estar en el hilo principal.
    withContext(Dispatchers.Main) {
        val cookies = CookieManager.getInstance()
        // Se espera al callback: removeAllCookies es asíncrono y sin esto el logout podría terminar
        // (y una nueva pantalla de login abrirse) con las cookies todavía en disco.
        suspendCancellableCoroutine { cont ->
            cookies.removeAllCookies { cont.resume(Unit) }
        }
        cookies.flush()
        // localStorage/sessionStorage del dominio de Nextcloud: la página de login los usa y
        // sobreviven a las cookies.
        WebStorage.getInstance().deleteAllData()
    }
}
