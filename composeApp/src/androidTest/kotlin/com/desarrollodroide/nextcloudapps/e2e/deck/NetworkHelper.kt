package com.desarrollodroide.nextcloudapps.e2e.deck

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
        Thread.sleep(500)
    }

    /**
     * Enables all network connectivity (WiFi + Mobile Data).
     * Use this to restore connectivity after offline tests.
     */
    fun goOnline() {
        enableWifi()
        enableMobileData()
        Thread.sleep(2000) // Wait for full reconnection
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
