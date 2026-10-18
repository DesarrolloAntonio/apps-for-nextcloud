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
 * Lo común de las tres entradas de la hoja de compartir (Bookmarks, Notes, Deck). Cada una es una
 * actividad transparente con su hoja: ver ShareToBookmarksActivity.
 */

/**
 * Base de las tres: la hoja no sobrevive a irse a segundo plano. Si se quedaba viva (se salía con
 * «inicio» sin guardar ni cancelar), el siguiente «compartir» reutilizaba esa instancia con el
 * `Intent` viejo y la hoja decía «There's nothing to add» (Pixel 6a, 2026-09-29). La hoja de
 * Telegram hace lo mismo: se cierra en cuanto dejas de verla.
 */
abstract class ShareSheetActivity : ComponentActivity() {
    override fun onStop() {
        super.onStop()
        if (!isChangingConfigurations) finish()
    }
}

/** Preferencias de las hojas de compartir: el último destino elegido en cada una. */
internal const val SHARE_PREFS = "share_targets"

/** Lo compartido en el `Intent` (`EXTRA_TEXT` + `EXTRA_SUBJECT`). */
internal fun Activity.sharedText(): SharedText? = parseSharedText(
    text = intent.getStringExtra(Intent.EXTRA_TEXT),
    subject = intent.getStringExtra(Intent.EXTRA_SUBJECT)
)

/** Sin sesión: abre la app para iniciarla y cierra la hoja. */
internal fun Activity.openAppAndFinish() {
    startActivity(Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    finish()
}

/** Confirma el guardado y vuelve a la app de la que se venía. */
internal fun Activity.confirmAndFinish(savedMessage: String, pending: Boolean) {
    // Sin red: se sube sola en cuanto vuelva, sin tener que abrir la app (ver PendingSyncWorker).
    if (pending) PendingSyncScheduler.schedule(applicationContext)
    val message = if (pending) "$savedMessage. It will sync when you're back online." else savedMessage
    Toast.makeText(this, message, Toast.LENGTH_SHORT).show()
    finish()
}

/** Si hay red de verdad ahora mismo: para avisar de «pendiente» al añadir a algo que ya existe. */
internal fun Context.isOnline(): Boolean {
    val connectivity = getSystemService(ConnectivityManager::class.java) ?: return false
    val capabilities = connectivity.getNetworkCapabilities(connectivity.activeNetwork) ?: return false
    return capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
}
