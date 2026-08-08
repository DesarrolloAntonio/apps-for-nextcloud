package com.desarrollodroide.nextcloudapps.feature.settings.platform

import platform.Foundation.NSURL
import platform.UIKit.UIApplication
import platform.Foundation.NSBundle

class IosPlatformActions : PlatformActions {

    override fun openAppSettings() {
        val settingsUrl = NSURL(string = "app-settings:")
        if (settingsUrl != null && UIApplication.sharedApplication.canOpenURL(settingsUrl)) {
            UIApplication.sharedApplication.openURL(settingsUrl)
        }
    }

    override fun shareText(text: String) {
        // iOS sharing requires a UIViewController context
        // This would typically be handled through a platform-specific implementation
    }

    override fun openUrl(url: String) {
        val nsUrl = NSURL(string = url)
        if (nsUrl != null && UIApplication.sharedApplication.canOpenURL(nsUrl)) {
            UIApplication.sharedApplication.openURL(nsUrl)
        }
    }

    override fun getAppVersion(): String {
        val bundle = NSBundle.mainBundle
        val version = bundle.objectForInfoDictionaryKey("CFBundleShortVersionString") as? String ?: "Unknown"
        val build = bundle.objectForInfoDictionaryKey("CFBundleVersion") as? String ?: "Unknown"
        return "$version ($build)"
    }

    override fun isDynamicColorSupported(): Boolean {
        // iOS doesn't support dynamic colors from wallpaper
        return false
    }

    // El desenfoque de las barras es cosa de Compose/Haze en Android; SwiftUI usa lo suyo.
    override fun isBlurSupported(): Boolean = false
}
