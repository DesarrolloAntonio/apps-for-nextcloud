package com.desarrollodroide.nextcloudapps.model

/**
 * The one-time code of an `nc://onetime-login/` QR is not valid any more: already used or expired.
 *
 * It has its own type because the UI says something very specific ("generate another one and scan again"), and
 * telling it apart by the message text breaks as soon as someone rewords it.
 *
 * On the server this comes back as a **403** from the `getapppassword-onetime` endpoint, which here does NOT
 * mean 2FA but "this session does not come from a one-time token".
 */
class OneTimeCodeAlreadyUsedException : Exception("One-time login code already used or expired")
