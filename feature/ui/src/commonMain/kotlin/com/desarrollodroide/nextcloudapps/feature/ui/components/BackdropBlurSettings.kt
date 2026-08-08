package com.desarrollodroide.nextcloudapps.feature.ui.components

import androidx.compose.runtime.staticCompositionLocalOf

/**
 * AND-761: si el usuario quiere el desenfoque de fondo en las barras.
 *
 * Va por `CompositionLocal` y no por parámetro para no tocar la decena de sitios que llaman
 * a `rememberBackdropBlurState()`; quien lo pone es la raíz de la app, leyendo el ajuste.
 * Vive en `commonMain` —aunque el desenfoque sea cosa de Android— porque el que lo provee es
 * el tema, que es común. Por defecto encendido, como estaba antes del interruptor.
 */
val LocalBackdropBlurEnabled = staticCompositionLocalOf { true }
