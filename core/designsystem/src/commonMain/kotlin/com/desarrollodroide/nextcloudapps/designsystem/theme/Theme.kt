package com.desarrollodroide.nextcloudapps.designsystem.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val LightColorScheme = lightColorScheme(
    primary = Color(0xFF0082C9),
    secondary = Color(0xFF17a2b8),
    tertiary = Color(0xFF745FAF)
)

private val DarkColorScheme = darkColorScheme(
    primary = Color(0xFF0082C9),
    secondary = Color(0xFF17a2b8),
    tertiary = Color(0xFF745FAF)
)

@Composable
fun NextcloudTheme(
    darkTheme: Boolean = false,
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme

    MaterialTheme(
        colorScheme = colorScheme,
        content = content
    )
}
