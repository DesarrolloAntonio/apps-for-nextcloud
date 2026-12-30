package com.desarrollodroide.nextcloudapps.feature.settings.ui.screens

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.os.Build
import android.widget.Toast
import androidx.core.net.toUri
import com.desarrollodroide.nextcloudapps.common.utils.openUrl
import com.desarrollodroide.nextcloudapps.model.AppLinks
import com.desarrollodroide.nextcloudapps.settings.R
import com.desarrollodroide.nextcloudapps.ui.R as UiR

/** Package of the Play release. Not `context.packageName`: the debug build has the `.debug` suffix. */
private const val PLAY_PACKAGE = "com.desarrollodroide.nextcloudapps"

private const val PLAY_STORE_URL = "https://play.google.com/store/apps/details?id=$PLAY_PACKAGE"

/**
 * *Rate on Google Play*: the listing in the Play app (`market://`) and, if there is no Play Store
 * (a phone without Google services), the same listing in the browser.
 */
internal fun openPlayStoreListing(context: Context) {
    try {
        context.startActivity(Intent(Intent.ACTION_VIEW, "market://details?id=$PLAY_PACKAGE".toUri()))
    } catch (e: ActivityNotFoundException) {
        try {
            context.startActivity(Intent(Intent.ACTION_VIEW, PLAY_STORE_URL.toUri()))
        } catch (e: ActivityNotFoundException) {
            Toast.makeText(context, R.string.settings_no_app_found_to_open_google_play, Toast.LENGTH_SHORT).show()
        }
    }
}

/** *Share app*: the system share sheet with a line of text and the Play link. */
internal fun shareApp(context: Context) {
    val send = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_SUBJECT, context.getString(UiR.string.common_apps_for_nextcloud))
        putExtra(
            Intent.EXTRA_TEXT,
            context.getString(R.string.settings_share_app_text, PLAY_STORE_URL)
        )
    }
    context.startActivity(Intent.createChooser(send, context.getString(R.string.settings_share_app)))
}

/**
 * *Report a problem*: opens the mail client with the `mailto:` from [AppLinks.reportProblemMailto].
 * Without a mail client (rare, but it happens on tablets without an account) it falls back to the
 * help page, which has the same address written out, instead of doing nothing.
 */
internal fun openReportProblemEmail(context: Context, appVersion: String) {
    val mailto = AppLinks.reportProblemMailto(
        appVersion = appVersion,
        os = "Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})",
        device = "${Build.MANUFACTURER} ${Build.MODEL}"
    )
    try {
        context.startActivity(Intent(Intent.ACTION_SENDTO, mailto.toUri()))
    } catch (e: ActivityNotFoundException) {
        if (AppLinks.hasHelp) {
            openUrl(AppLinks.HELP)
        } else {
            Toast.makeText(context, R.string.settings_no_email_app_found, Toast.LENGTH_SHORT).show()
        }
    }
}
