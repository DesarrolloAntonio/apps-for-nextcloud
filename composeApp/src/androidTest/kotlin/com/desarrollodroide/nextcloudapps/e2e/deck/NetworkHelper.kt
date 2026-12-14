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
     * Waits for the system to really consider the network lost. With only half a second, the first
     * test of a run was sometimes still online: the column «created offline» reached the server
     * immediately (seen in Deck's activity log) and the test ended up testing something else.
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
     * Waits for the network to be **really** available, instead of sleeping a fixed time.
     *
     * `enableWifi()` + 2 s was not enough: on the emulator reconnecting WiFi takes much longer, and
     * the server is reached through a VPN tunnel **on top of** that WiFi. The offline test would
     * finish, its `tearDown` «restored» the network and the next test started without a
     * connection: it failed with an «X should exist» that looks like an app bug and is really the
     * network not being back yet.
     *
     * It is the most likely explanation for several suites passing on their own and failing in the
     * full run.
     */
    fun awaitConnectivity(timeoutMs: Long = 45_000) {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val deadline = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < deadline) {
            val caps = cm.activeNetwork?.let { cm.getNetworkCapabilities(it) }
            val ready = caps != null &&
                caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
                caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
            if (ready) {
                // An extra pause: `VALIDATED` means there is internet, not that the VPN tunnel to
                // the server has been rebuilt.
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
