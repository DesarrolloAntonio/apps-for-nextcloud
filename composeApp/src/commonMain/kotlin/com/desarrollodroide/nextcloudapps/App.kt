package com.desarrollodroide.nextcloudapps

import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.*
import org.jetbrains.compose.ui.tooling.preview.Preview
import org.jetbrains.compose.reload.DevelopmentEntryPoint
import com.desarrollodroide.nextcloudapps.navigation.NextcloudNavHost
import com.desarrollodroide.nextcloudapps.theme.AppTheme
import org.koin.compose.KoinContext

@Composable
@Preview
fun App() {
    DevelopmentEntryPoint {
        AppTheme {
            KoinContext {
                NextcloudNavHost()
            }
        }
    }
}
