package com.desarrollodroide.nextcloudapps.feature.deck.ui.adaptive

import android.content.ClipboardManager
import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import android.webkit.MimeTypeMap
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Un fichero listo para subir como adjunto. */
data class PickedFile(
    val fileName: String,
    val bytes: ByteArray
) {
    // data class + ByteArray: equals/hashCode a mano o compara referencias.
    override fun equals(other: Any?): Boolean =
        this === other || (other is PickedFile && fileName == other.fileName && bytes.contentEquals(other.bytes))

    override fun hashCode(): Int = 31 * fileName.hashCode() + bytes.contentHashCode()
}

/**
 * ¿Hay una imagen en el portapapeles ahora mismo?
 *
 * Mira sólo la **descripción** del clip, que es barata; leer los bytes se deja para
 * cuando el usuario le dé al botón. Se recalcula al volver a primer plano porque
 * desde Android 10 `primaryClip` devuelve null si la app no tiene el foco: lo normal
 * es copiar en otra app y volver, y ahí es donde hay que preguntar otra vez.
 */
@Composable
fun rememberClipboardHasImage(): Boolean {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var hasImage by remember { mutableStateOf(false) }

    DisposableEffect(lifecycleOwner) {
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        val refresh = {
            hasImage = clipboard?.primaryClipDescription?.hasMimeType("image/*") == true
        }
        refresh()

        val clipListener = ClipboardManager.OnPrimaryClipChangedListener { refresh() }
        clipboard?.addPrimaryClipChangedListener(clipListener)

        val lifecycleObserver = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) refresh()
        }
        lifecycleOwner.lifecycle.addObserver(lifecycleObserver)

        onDispose {
            clipboard?.removePrimaryClipChangedListener(clipListener)
            lifecycleOwner.lifecycle.removeObserver(lifecycleObserver)
        }
    }
    return hasImage
}

/**
 * Lee la imagen del portapapeles. Devuelve null si no hay ninguna, si no se puede
 * abrir o si viene vacía — el llamante lo cuenta como «no se pudo pegar».
 */
fun readClipboardImage(context: Context): PickedFile? {
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return null
    val clip = clipboard.primaryClip ?: return null
    if (clip.itemCount == 0) return null
    val uri = clip.getItemAt(0).uri ?: return null

    val mimeType = context.contentResolver.getType(uri) ?: return null
    if (!mimeType.startsWith("image/")) return null

    val bytes = runCatching {
        context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
    }.getOrNull() ?: return null
    if (bytes.isEmpty()) return null

    val extension = MimeTypeMap.getSingleton().getExtensionFromMimeType(mimeType) ?: "png"
    val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
    return PickedFile(fileName = "Clipboard_$stamp.$extension", bytes = bytes)
}

/** Lee el fichero elegido en el selector del sistema, con su nombre real si lo trae. */
fun readPickedFile(context: Context, uri: Uri): PickedFile? {
    val bytes = runCatching {
        context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
    }.getOrNull() ?: return null
    if (bytes.isEmpty()) return null
    return PickedFile(fileName = displayName(context, uri), bytes = bytes)
}

private fun displayName(context: Context, uri: Uri): String {
    val fromProvider = runCatching {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { cursor ->
                if (cursor.moveToFirst()) cursor.getString(0) else null
            }
    }.getOrNull()
    if (!fromProvider.isNullOrBlank()) return fromProvider

    val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
    val extension = context.contentResolver.getType(uri)
        ?.let { MimeTypeMap.getSingleton().getExtensionFromMimeType(it) }
    return if (extension != null) "Attachment_$stamp.$extension" else "Attachment_$stamp"
}
