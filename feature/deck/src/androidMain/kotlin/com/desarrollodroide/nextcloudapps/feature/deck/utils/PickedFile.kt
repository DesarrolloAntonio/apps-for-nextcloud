package com.desarrollodroide.nextcloudapps.feature.deck.utils

import android.content.ClipboardManager
import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import android.webkit.MimeTypeMap
import androidx.annotation.WorkerThread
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
 * Reads the image from the clipboard. Returns null if there is none, if it cannot be opened or
 * if it is empty; the caller counts that as "could not paste".
 *
 * Neither this nor [readPickedFile] can be called from the main thread: the whole file is read.
 */
@WorkerThread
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
@WorkerThread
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
