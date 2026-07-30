package com.desarrollodroide.nextcloudapps.feature.login.ui.components

import androidx.compose.runtime.Composable

/**
 * En iOS la pantalla de login es SwiftUI nativa (`LoginView.swift`) y el lector de QR también
 * (`QRScannerView.swift`, con `AVFoundation`). Esta pantalla de Compose no se usa en iOS, así que
 * aquí no hay lector: se declara que no está disponible y el botón no llega a pintarse.
 */
actual fun isQrLoginScannerAvailable(): Boolean = false

@Composable
actual fun QrLoginScanner(
    onScanned: (String) -> Unit,
    onDismiss: () -> Unit
) {
    // Inalcanzable: `isQrLoginScannerAvailable()` es false, nadie abre esto.
    onDismiss()
}
