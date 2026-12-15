package com.desarrollodroide.nextcloudapps.common.utils

/**
 * Clears the cookies and storage of the WebView used by Nextcloud's Login Flow v2.
 *
 * Logout has to call this as well as clearing Room, the ETags and the session: the WebView keeps
 * the Nextcloud session cookie on its own. If it stayed, "Add account" would open a login page
 * **already authenticated as the previous user**, and tapping "Grant access" would be enough to get
 * into their account without typing credentials.
 */
expect suspend fun clearWebViewSession()
