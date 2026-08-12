package com.desarrollodroide.nextcloudapps.feature.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

/**
 * El indicador de «cargando» de la app.
 *
 * En **Android** es el `LoadingIndicator` de Material 3 Expressive: en vez de la rueda de siempre,
 * una forma que va **mutando** entre siete polígonos mientras gira. Es el indicador que Google
 * recomienda desde la revisión expresiva y se nota bastante más vivo que el `CircularProgress`.
 *
 * En **iOS** se queda el `CircularProgressIndicator` de siempre, y no por pereza: el artefacto con
 * las APIs expresivas (material3 `1.11.0-alpha07`) sólo se añade en `androidMain` —ver
 * `ComposeMultiplatformConventionPlugin`—, así que en el resto de targets `LoadingIndicator` no
 * existe. De ahí el expect/actual: las 26 llamadas que viven en `commonMain` no pueden nombrarlo
 * directamente.
 *
 * Cuando CMP traiga material3 1.11+ para todos los targets, el `actual` de iOS puede pasar a usar
 * el mismo `LoadingIndicator` y este comentario sobra.
 */
@Composable
expect fun AppLoadingIndicator(modifier: Modifier = Modifier)
