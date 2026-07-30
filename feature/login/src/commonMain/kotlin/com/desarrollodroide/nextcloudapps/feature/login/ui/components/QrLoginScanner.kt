package com.desarrollodroide.nextcloudapps.feature.login.ui.components

import androidx.compose.runtime.Composable

/**
 * ¿Se puede leer un QR aquí?
 *
 * En iOS la pantalla de login es SwiftUI nativa y el lector vive allí (`QRScannerView.swift`), así
 * que la implementación de Compose devuelve `false` y el botón ni se pinta. Es `expect`/`actual` y
 * no un `if (Platform.isAndroid)` para que la dependencia de CameraX no llegue a la build de iOS.
 */
expect fun isQrLoginScannerAvailable(): Boolean

/**
 * Lector de QR a pantalla completa.
 *
 * Llama a [onScanned] **una sola vez**: el que lo implemente tiene que dejar de leer en cuanto
 * acierte, o un QR delante de la cámara dispara treinta logins por segundo.
 *
 * El texto que sale de aquí es entrada no fiable — cualquiera puede imprimir un QR. Quien lo reciba
 * debe pasarlo por `parseNextcloudLoginLink`, que es quien decide si eso es un login o basura.
 */
@Composable
expect fun QrLoginScanner(
    onScanned: (String) -> Unit,
    onDismiss: () -> Unit
)
