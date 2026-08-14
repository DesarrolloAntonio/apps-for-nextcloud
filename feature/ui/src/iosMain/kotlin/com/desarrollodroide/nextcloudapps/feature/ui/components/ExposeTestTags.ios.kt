package com.desarrollodroide.nextcloudapps.feature.ui.components

import androidx.compose.ui.Modifier

/**
 * En iOS no hay equivalente ni hace falta: XCUITest selecciona por `accessibilityIdentifier`, que
 * ya es visible sin declarar nada. Ver el KDoc de la declaración `expect`.
 */
actual fun Modifier.exposeTestTags(): Modifier = this
