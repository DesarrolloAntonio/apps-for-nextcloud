package com.desarrollodroide.nextcloudapps.feature.login.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

@Composable
expect fun LoginWebView(
    url: String,
    modifier: Modifier = Modifier,
    onPageStarted: (String) -> Unit = {},
    onPageFinished: (String) -> Unit = {},
    onError: (String) -> Unit = {}
)
