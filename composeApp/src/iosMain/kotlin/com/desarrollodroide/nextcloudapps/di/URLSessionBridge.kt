package com.desarrollodroide.nextcloudapps.di

import com.desarrollodroide.nextcloudapps.network.di.nextcloud.URLSessionProvider
import io.ktor.client.engine.darwin.KtorNSURLSessionDelegate
import platform.Foundation.NSURLSession

/**
 * Bridge object to allow Swift to configure a custom URLSession for Ktor.
 * This is exposed to Swift as part of the ComposeApp framework.
 *
 * Usage from Swift:
 * ```swift
 * let delegate = KtorNSURLSessionDelegate()
 * let session = URLSession(configuration: config, delegate: delegate, delegateQueue: nil)
 * URLSessionBridge.shared.setCustomSession(session, delegate)
 * ```
 *
 * Call BEFORE doInitKoin() so the custom session is available when HttpClient is created.
 */
object URLSessionBridge {
    /**
     * Creates a new KtorNSURLSessionDelegate for use with URLSession.
     * Swift should use this to create the delegate, then pass it to setCustomSession.
     */
    fun createDelegate(): KtorNSURLSessionDelegate {
        return KtorNSURLSessionDelegate()
    }

    /**
     * Sets a custom URLSession and delegate to be used by Ktor's HttpClient.
     * Call this before doInitKoin() for the custom session to take effect.
     *
     * @param session The URLSession configured with custom URLProtocol (e.g., for offline simulation)
     * @param delegate The KtorNSURLSessionDelegate created via createDelegate()
     */
    fun setCustomSession(session: NSURLSession, delegate: KtorNSURLSessionDelegate) {
        URLSessionProvider.customSession = session
        URLSessionProvider.customDelegate = delegate
    }

    /**
     * Clears the custom session so Ktor uses its default URLSession.
     */
    fun clearCustomSession() {
        URLSessionProvider.customSession = null
        URLSessionProvider.customDelegate = null
    }
}
