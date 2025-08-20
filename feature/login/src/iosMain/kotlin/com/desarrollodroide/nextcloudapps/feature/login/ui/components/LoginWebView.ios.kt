package com.desarrollodroide.nextcloudapps.feature.login.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier

// TODO: Implement with WKWebView
@Composable
actual fun LoginWebView(
    url: String,
    modifier: Modifier,
    onPageStarted: (String) -> Unit,
    onPageFinished: (String) -> Unit,
    onError: (String) -> Unit
) {
    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.Center
    ) {
        Text("WebView not yet implemented for iOS\nURL: $url")
    }
}
