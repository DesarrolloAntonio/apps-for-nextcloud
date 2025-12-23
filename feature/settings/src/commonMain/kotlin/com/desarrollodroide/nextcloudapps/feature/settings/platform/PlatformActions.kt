package com.desarrollodroide.nextcloudapps.feature.settings.platform

interface PlatformActions {
    fun openAppSettings()
    fun shareText(text: String)
    fun openUrl(url: String)
    fun getAppVersion(): String
    fun isDynamicColorSupported(): Boolean
}
