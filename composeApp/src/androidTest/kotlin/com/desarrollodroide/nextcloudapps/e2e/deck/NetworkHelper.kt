package com.desarrollodroide.nextcloudapps.e2e.deck

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.UiDevice

/**
 * Helper class to control network state during E2E tests.
 * Requires the test APK to have the following permissions in the manifest:
 * - android.permission.CHANGE_NETWORK_STATE
 * - android.permission.ACCESS_NETWORK_STATE
 *
 * Note: These commands require the test to run on an emulator or rooted device,
 * or with special permissions granted via adb shell.
 */
object NetworkHelper {

    private val uiDevice: UiDevice by lazy {
        UiDevice.getInstance(InstrumentationRegistry.getInstrumentation())
    }

    /**
     * Disables WiFi on the device/emulator.
     * Works on emulators and rooted devices.
     */
    fun disableWifi() {
        uiDevice.executeShellCommand("svc wifi disable")
        Thread.sleep(500)
    }

    /**
     * Enables WiFi on the device/emulator.
     */
    fun enableWifi() {
        uiDevice.executeShellCommand("svc wifi enable")
        Thread.sleep(2000) // Wait for reconnection
    }

    /**
     * Disables mobile data on the device/emulator.
     */
    fun disableMobileData() {
        uiDevice.executeShellCommand("svc data disable")
        Thread.sleep(500)
    }

    /**
     * Enables mobile data on the device/emulator.
     */
    fun enableMobileData() {
        uiDevice.executeShellCommand("svc data enable")
        Thread.sleep(1000)
    }

    /**
     * Disables all network connectivity (WiFi + Mobile Data).
     * Use this to simulate offline mode.
     */
    fun goOffline() {
        disableWifi()
        disableMobileData()
        awaitNoConnectivity()
    }

    /**
     * Espera a que el sistema dé de verdad la red por perdida. Con sólo medio segundo, el primer test
     * de una pasada a veces seguía en línea: la columna «creada sin red» llegaba al servidor en el
     * acto (medido 2026-10-08 en el registro de actividad de Deck) y el test probaba otra cosa.
     */
    fun awaitNoConnectivity(timeoutMs: Long = 15_000) {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val deadline = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < deadline) {
            val caps = cm.activeNetwork?.let { cm.getNetworkCapabilities(it) }
            if (caps == null || !caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)) {
                Thread.sleep(500)
                return
            }
            Thread.sleep(500)
        }
    }

    /**
     * Enables all network connectivity (WiFi + Mobile Data).
     * Use this to restore connectivity after offline tests.
     */
    fun goOnline() {
        enableWifi()
        enableMobileData()
        awaitConnectivity()
    }

    /**
     * Espera a que la red esté **de verdad** disponible, en vez de dormir un rato fijo.
     *
     * `enableWifi()` + 2 s no bastaba: en el emulador reconectar el WiFi tarda bastante más, y el
     * NAS se alcanza por Tailscale **encima** de ese WiFi. El test offline terminaba, su
     * `tearDown` «restauraba» la red y el siguiente test arrancaba sin conexión: fallaba con un
     * «X debería existir» que parece un bug de la app y es la red que aún no había vuelto.
     *
     * Es la explicación más probable de que varias suites pasen en solitario y caigan en la
     * pasada completa (2026-08-21).
     */
    fun awaitConnectivity(timeoutMs: Long = 45_000) {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val deadline = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < deadline) {
            val caps = cm.activeNetwork?.let { cm.getNetworkCapabilities(it) }
            val listo = caps != null &&
                caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
                caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
            if (listo) {
                // Un respiro extra: `VALIDATED` es que hay internet, no que Tailscale haya
                // rehecho el túnel hasta el NAS.
                Thread.sleep(2_000)
                return
            }
            Thread.sleep(1_000)
        }
    }

    /**
     * Enables airplane mode.
     * Note: This may require additional permissions on some devices.
     */
    fun enableAirplaneMode() {
        uiDevice.executeShellCommand("settings put global airplane_mode_on 1")
        uiDevice.executeShellCommand("am broadcast -a android.intent.action.AIRPLANE_MODE --ez state true")
        Thread.sleep(1000)
    }

    /**
     * Disables airplane mode.
     */
    fun disableAirplaneMode() {
        uiDevice.executeShellCommand("settings put global airplane_mode_on 0")
        uiDevice.executeShellCommand("am broadcast -a android.intent.action.AIRPLANE_MODE --ez state false")
        Thread.sleep(2000)
    }

    /**
     * Executes a block of code while offline, then restores connectivity.
     * Ensures network is restored even if the block throws an exception.
     */
    inline fun <T> withOfflineMode(block: () -> T): T {
        goOffline()
        return try {
            block()
        } finally {
            goOnline()
        }
    }
}
