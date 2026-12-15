package com.desarrollodroide.nextcloudapps.share

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.widget.Toast
import androidx.activity.ComponentActivity
import com.desarrollodroide.nextcloudapps.MainActivity
import com.desarrollodroide.nextcloudapps.sync.PendingSyncScheduler
import com.desarrollodroide.nextcloudapps.feature.ui.components.share.SharedText
import com.desarrollodroide.nextcloudapps.feature.ui.components.share.parseSharedText

/*
 * What the three entry points of the share sheet (Bookmarks, Notes, Deck) have in common. Each one
 * is a transparent activity with its sheet: see ShareToBookmarksActivity.
 */

/**
 * Base of the three: the sheet does not survive going to the background. If it stayed alive (the
 * user left with "home" without saving or cancelling), the next "share" reused that instance with
 * the old `Intent` and the sheet said "There's nothing to add". Telegram's sheet does the same:
 * it closes as soon as you stop seeing it.
 */
abstract class ShareSheetActivity : ComponentActivity() {
    override fun onStop() {
        super.onStop()
        if (!isChangingConfigurations) finish()
    }
}

/** Preferences of the share sheets: the last destination chosen in each one. */
internal const val SHARE_PREFS = "share_targets"

/** What was shared in the `Intent` (`EXTRA_TEXT` + `EXTRA_SUBJECT`). */
internal fun Activity.sharedText(): SharedText? = parseSharedText(
    // As a `CharSequence`: some apps share text with format, and `getStringExtra` returns null for it.
    text = intent.getCharSequenceExtra(Intent.EXTRA_TEXT)?.toString(),
    subject = intent.getStringExtra(Intent.EXTRA_SUBJECT)
)

/** No session: opens the app so the user can sign in, and closes the sheet. */
internal fun Activity.openAppAndFinish() {
    startActivity(Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    finish()
}

/** Confirms the save and returns to the app the user came from. */
internal fun Activity.confirmAndFinish(savedMessage: String, pending: Boolean) {
    // Without network: it uploads by itself as soon as it is back, without opening the app (see PendingSyncWorker).
    if (pending) PendingSyncScheduler.schedule(applicationContext)
    val message = if (pending) "$savedMessage. It will sync when you're back online." else savedMessage
    Toast.makeText(this, message, Toast.LENGTH_SHORT).show()
    finish()
}

/** Whether there is really network right now: to warn "pending" when adding to something that already exists. */
internal fun Context.isOnline(): Boolean {
    val connectivity = getSystemService(ConnectivityManager::class.java) ?: return false
    val capabilities = connectivity.getNetworkCapabilities(connectivity.activeNetwork) ?: return false
    return capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
}
