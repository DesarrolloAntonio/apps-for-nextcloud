package com.desarrollodroide.nextcloudapps.feature.deck.ui.components.details

import androidx.compose.runtime.Composable

/**
 * Intercepta el gesto/botón de «atrás» mientras [enabled] sea cierto.
 *
 * Existe porque `BackHandler` vive en `androidx.activity.compose`, que es sólo de Android, y esta
 * pantalla es código común. En iOS la UI de Deck es SwiftUI —este Composable no se usa allí— así
 * que el `actual` de iOS no hace nada.
 */
@Composable
expect fun InterceptBackWhile(enabled: Boolean, onBack: () -> Unit)
