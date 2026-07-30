package com.desarrollodroide.nextcloudapps.model

/**
 * El código de un solo uso de un QR `nc://onetime-login/` ya no vale: se gastó o caducó.
 *
 * Tiene tipo propio porque la UI dice algo muy concreto («genera otro y vuelve a escanear»), y
 * distinguirlo por el texto del mensaje se rompe a la primera que alguien lo reescriba.
 *
 * En el servidor esto sale como un **403** del endpoint `getapppassword-onetime`, que ahí NO
 * significa 2FA sino «esta sesión no viene de un token de un solo uso».
 */
class OneTimeCodeAlreadyUsedException : Exception("One-time login code already used or expired")
