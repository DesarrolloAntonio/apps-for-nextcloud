package com.desarrollodroide.nextcloudapps.feature.ui.components.share

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import androidx.annotation.DrawableRes
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.core.graphics.drawable.IconCompat

/*
 * Las tres entradas de la hoja de compartir del sistema y sus atajos de Direct Share.
 *
 * Vive aquí, en feature/ui, porque la tocan dos módulos que no se ven entre sí: las actividades de
 * composeApp (publican el atajo al guardar) y Ajustes (enciende y apaga cada entrada). Por eso las
 * actividades se nombran por su clase en texto y no por `::class`.
 */

/**
 * Un destino de la hoja de compartir. [category] tiene que coincidir con la del `share-target` de
 * `res/xml/shortcuts.xml` de composeApp: es lo que une el atajo con su actividad.
 */
enum class ShareTarget(val key: String, val label: String, val activityClass: String, val category: String) {
    BOOKMARKS(
        key = "bookmarks",
        label = "Save to Bookmarks",
        activityClass = "com.desarrollodroide.nextcloudapps.share.ShareToBookmarksActivity",
        category = "com.desarrollodroide.nextcloudapps.share.category.BOOKMARKS"
    ),
    NOTES(
        key = "notes",
        label = "Save to Notes",
        activityClass = "com.desarrollodroide.nextcloudapps.share.ShareToNotesActivity",
        category = "com.desarrollodroide.nextcloudapps.share.category.NOTES"
    ),
    DECK(
        key = "deck",
        label = "Add to Deck",
        activityClass = "com.desarrollodroide.nextcloudapps.share.ShareToDeckActivity",
        category = "com.desarrollodroide.nextcloudapps.share.category.DECK"
    )
}

private const val MAIN_ACTIVITY = "com.desarrollodroide.nextcloudapps.MainActivity"

private fun ShareTarget.component(context: Context) = ComponentName(context.packageName, activityClass)

/**
 * Si la entrada sale en la hoja de compartir. Se apaga deshabilitando la actividad: el sistema deja
 * de ofrecerla (y sus atajos con ella) sin tocar el manifiesto.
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
 * Publica el atajo de Direct Share del último destino usado en [target] («Deck · Inbox › To do»
 * arriba del todo en la hoja del sistema) y quita el anterior de ese mismo destino: uno por
 * entrada, así que nunca hay más de tres.
 *
 * El atajo no guarda nada él solo: abre la misma hoja con ese destino ya marcado.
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
        .setShortLabel(shortLabel.ifBlank { target.label })
        .setLongLabel(longLabel.ifBlank { target.label })
        .setIcon(IconCompat.createWithResource(context, icon))
        .setCategories(setOf(target.category))
        // Obligatorio aunque la hoja de compartir no lo use (abre la actividad del `share-target`
        // con lo compartido). Lo usa el lanzador, que también enseña los atajos dinámicos al
        // mantener pulsado el icono: ahí no hay nada compartido, así que abre la app.
        .setIntent(Intent(Intent.ACTION_MAIN).setClassName(context, MAIN_ACTIVITY))
        .setLongLived(true)
        .build()
    runCatching { ShortcutManagerCompat.pushDynamicShortcut(context, shortcut) }
}

/** Quita los atajos de [target], o todos si es `null` (al cerrar sesión o desde Ajustes). */
fun removeShareShortcuts(context: Context, target: ShareTarget? = null) {
    val ids = ShortcutManagerCompat.getDynamicShortcuts(context)
        .map { it.id }
        .filter { id -> parseShareShortcutId(id)?.let { target == null || it.first == target } == true }
    if (ids.isNotEmpty()) ShortcutManagerCompat.removeLongLivedShortcuts(context, ids)
}

/** Quita un atajo cuyo destino ya no existe (tablero archivado, carpeta borrada). */
fun removeShareShortcut(context: Context, id: String) {
    ShortcutManagerCompat.removeLongLivedShortcuts(context, listOf(id))
}

/**
 * El destino del atajo de Direct Share con el que se ha abierto la hoja, si viene de uno y es de
 * [target]. `null` si se ha elegido la app normal en la hoja de compartir.
 */
fun Intent.shareShortcutDestination(target: ShareTarget): String? =
    getStringExtra(ShortcutManagerCompat.EXTRA_SHORTCUT_ID)
        ?.let(::parseShareShortcutId)
        ?.takeIf { it.first == target }
        ?.second
