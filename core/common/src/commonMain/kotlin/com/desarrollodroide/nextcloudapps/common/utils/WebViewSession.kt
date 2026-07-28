package com.desarrollodroide.nextcloudapps.common.utils

/**
 * Borra las cookies y el almacenamiento del WebView usado por el Login Flow v2 de Nextcloud.
 *
 * COMMON-16: el logout limpiaba Room, los ETag y la sesión, pero NO el WebView. La cookie de
 * sesión de Nextcloud seguía en el dispositivo, así que al volver a "Añadir cuenta" la página de
 * login aparecía **ya autenticada como el usuario anterior** y bastaba con pulsar "Conceder acceso"
 * para reentrar en su cuenta sin escribir credenciales. Especialmente feo en un dispositivo
 * compartido, y también molesto para el caso legítimo de cambiar de cuenta.
 *
 * Un grep de `removeAllCookies` en el repo daba cero resultados antes de esto.
 */
expect suspend fun clearWebViewSession()
