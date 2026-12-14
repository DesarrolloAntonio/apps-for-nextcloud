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

/** A file ready to be uploaded as an attachment. */
data class PickedFile(
    val fileName: String,
    val bytes: ByteArray
) {
    // data class + ByteArray: equals/hashCode by hand, or it compares references.
    override fun equals(other: Any?): Boolean =
        this === other || (other is PickedFile && fileName == other.fileName && bytes.contentEquals(other.bytes))

    override fun hashCode(): Int = 31 * fileName.hashCode() + bytes.contentHashCode()
}

/**
 * Is there an image on the clipboard right now?
 *
 * It looks only at the clip **description**, which is cheap; reading the bytes is left for when
 * the user taps the button. It is recomputed on return to the foreground because since Android 10
 * `primaryClip` returns null if the app does not have focus: the usual flow is to copy in another
 * app and come back, and that is when it has to ask again.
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
 * Reads the image from the clipboard. Returns null if there is none, if it cannot be opened or
 * if it is empty; the caller counts that as "could not paste".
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

/** Reads the file chosen in the system picker, with its real name if it has one. */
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
