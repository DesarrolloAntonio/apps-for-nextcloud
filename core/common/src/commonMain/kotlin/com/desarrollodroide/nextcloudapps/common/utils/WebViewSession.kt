package com.desarrollodroide.nextcloudapps.common.utils

/**
 * Clears the cookies and storage of the WebView used by Nextcloud's Login Flow v2.
 *
 * Logout used to clear Room, the ETags and the session, but not the WebView. The Nextcloud
 * session cookie stayed on the device, so when the user came back to "Add account" the login page
 * was **already authenticated as the previous user** and tapping "Grant access" was enough to get
 * into their account without typing credentials. Especially bad on a shared device, and also
 * annoying for the legitimate case of switching accounts.
 */
expect suspend fun clearWebViewSession()
