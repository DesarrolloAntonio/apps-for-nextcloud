package com.desarrollodroide.nextcloudapps.feature.login.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.UIKitInteropProperties
import androidx.compose.ui.viewinterop.UIKitView
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.readValue
import platform.CoreGraphics.CGRectZero
import platform.Foundation.NSURL
import platform.Foundation.NSURLRequest
import platform.WebKit.WKWebView
import platform.WebKit.WKWebViewConfiguration

@OptIn(ExperimentalForeignApi::class)
@Composable
actual fun LoginWebView(
    url: String,
    modifier: Modifier,
    onPageStarted: (String) -> Unit,
    onPageFinished: (String) -> Unit,
    onError: (String) -> Unit
) {
    UIKitView(
        factory = {
            WKWebView(
                frame = CGRectZero.readValue(),
                configuration = WKWebViewConfiguration()
            ).apply {
                val nsUrl = NSURL(string = url)
                val request = NSURLRequest(uRL = nsUrl)
                loadRequest(request)
            }
        },
        modifier = modifier,
        update = { webView ->
            val currentUrl = webView.URL?.absoluteString
            if (currentUrl != url) {
                val nsUrl = NSURL(string = url)
                val request = NSURLRequest(uRL = nsUrl)
                webView.loadRequest(request)
            }
        },
        properties = UIKitInteropProperties(
            isInteractive = true,
            isNativeAccessibilityEnabled = true
        )
    )
}
