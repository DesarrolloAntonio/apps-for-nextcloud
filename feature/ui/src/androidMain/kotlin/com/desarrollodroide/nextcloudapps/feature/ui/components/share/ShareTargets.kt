package com.desarrollodroide.nextcloudapps.feature.ui.components.share

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.core.graphics.drawable.IconCompat
import com.desarrollodroide.nextcloudapps.ui.R

/*
 * The three entries of the system share sheet and their Direct Share shortcuts.
 *
 * It lives here, in feature/ui, because two modules that cannot see each other touch it: the
 * composeApp activities (they publish the shortcut when saving) and Settings (it turns each entry
 * on and off). That is why the activities are named by their class as text and not by `::class`.
 */

/**
 * A destination of the share sheet. [category] has to match the one in the `share-target` of
 * composeApp's `res/xml/shortcuts.xml`: it is what links the shortcut to its activity.
 */
enum class ShareTarget(
    val key: String,
    @param:StringRes val label: Int,
    val activityClass: String,
    val category: String
) {
    BOOKMARKS(
        key = "bookmarks",
        label = R.string.common_save_to_bookmarks,
        activityClass = "com.desarrollodroide.nextcloudapps.share.ShareToBookmarksActivity",
        category = "com.desarrollodroide.nextcloudapps.share.category.BOOKMARKS"
    ),
    NOTES(
        key = "notes",
        label = R.string.common_save_to_notes,
        activityClass = "com.desarrollodroide.nextcloudapps.share.ShareToNotesActivity",
        category = "com.desarrollodroide.nextcloudapps.share.category.NOTES"
    ),
    DECK(
        key = "deck",
        label = R.string.common_add_to_deck,
        activityClass = "com.desarrollodroide.nextcloudapps.share.ShareToDeckActivity",
        category = "com.desarrollodroide.nextcloudapps.share.category.DECK"
    )
}

private const val MAIN_ACTIVITY = "com.desarrollodroide.nextcloudapps.MainActivity"

private fun ShareTarget.component(context: Context) = ComponentName(context.packageName, activityClass)

/**
 * Whether the entry shows in the share sheet. It is turned off by disabling the activity: the
 * system stops offering it (and its shortcuts with it) without touching the manifest.
 */
fun ShareTarget.isEnabled(context: Context): Boolean =
    when (context.packageManager.getComponentEnabledSetting(component(context))) {
        PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
        PackageManager.COMPONENT_ENABLED_STATE_DISABLED_USER -> false
        else -> true
    }

fun ShareTarget.setEnabled(context: Context, enabled: Boolean) {
    context.packageManager.setComponentEnabledSetting(
        component(context),
        if (enabled) {
            PackageManager.COMPONENT_ENABLED_STATE_DEFAULT
        } else {
            PackageManager.COMPONENT_ENABLED_STATE_DISABLED
        },
        PackageManager.DONT_KILL_APP
    )
    if (!enabled) removeShareShortcuts(context, this)
}

/**
 * Publishes the Direct Share shortcut for the last destination used in [target] ("Deck · Inbox ›
 * To do" at the very top of the system sheet) and removes the previous one for that same target:
 * one per entry, so there are never more than three.
 *
 * The shortcut saves nothing by itself: it opens the same sheet with that destination already
 * selected.
 */
fun publishShareShortcut(
    context: Context,
    target: ShareTarget,
    destination: String,
    shortLabel: String,
    longLabel: String,
    @DrawableRes icon: Int
) {
    val id = shareShortcutId(target, destination)
    val stale = ShortcutManagerCompat.getDynamicShortcuts(context)
        .map { it.id }
        .filter { it != id && parseShareShortcutId(it)?.first == target }
    if (stale.isNotEmpty()) ShortcutManagerCompat.removeLongLivedShortcuts(context, stale)

    val shortcut = ShortcutInfoCompat.Builder(context, id)
        .setShortLabel(shortLabel.ifBlank { context.getString(target.label) })
        .setLongLabel(longLabel.ifBlank { context.getString(target.label) })
        .setIcon(IconCompat.createWithResource(context, icon))
        .setCategories(setOf(target.category))
        // Mandatory even though the share sheet does not use it (it opens the `share-target`
        // activity with the shared content). The launcher uses it, since it also shows dynamic
        // shortcuts on long-press of the icon: nothing is shared there, so it opens the app.
        .setIntent(Intent(Intent.ACTION_MAIN).setClassName(context, MAIN_ACTIVITY))
        .setLongLived(true)
        .build()
    runCatching { ShortcutManagerCompat.pushDynamicShortcut(context, shortcut) }
}

/** Removes the shortcuts of [target], or all of them if `null` (on logout or from Settings). */
fun removeShareShortcuts(context: Context, target: ShareTarget? = null) {
    val ids = ShortcutManagerCompat.getDynamicShortcuts(context)
        .map { it.id }
        .filter { id -> parseShareShortcutId(id)?.let { target == null || it.first == target } == true }
    if (ids.isNotEmpty()) ShortcutManagerCompat.removeLongLivedShortcuts(context, ids)
}

/** Removes a shortcut whose destination no longer exists (archived board, deleted folder). */
fun removeShareShortcut(context: Context, id: String) {
    ShortcutManagerCompat.removeLongLivedShortcuts(context, listOf(id))
}

/**
 * The destination of the Direct Share shortcut the sheet was opened with, if it comes from one and
 * belongs to [target]. `null` if the regular app was chosen in the share sheet.
 */
fun Intent.shareShortcutDestination(target: ShareTarget): String? =
    getStringExtra(ShortcutManagerCompat.EXTRA_SHORTCUT_ID)
        ?.let(::parseShareShortcutId)
        ?.takeIf { it.first == target }
        ?.second
