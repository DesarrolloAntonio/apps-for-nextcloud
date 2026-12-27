package com.desarrollodroide.nextcloudapps.feature.tripbook.ui.common

import android.content.Context
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.net.Uri
import com.desarrollodroide.nextcloudapps.feature.tripbook.ui.models.PickedImage
import java.io.ByteArrayOutputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** The kinds the server takes as they are. The two names of the photos of an iPhone are the same one. */
private val TAKEN = mapOf(
    "image/jpeg" to "image/jpeg", "image/png" to "image/png", "image/webp" to "image/webp",
    "image/heic" to "image/heic", "image/heif" to "image/heic"
)
private const val MAX_BYTES = 25 * 1024 * 1024
private const val MAX_SIDE = 4096
private const val QUALITY = 90

/** Reads an image the user has chosen: as it is if the server takes it, or made into a JPEG. Null if it cannot be read. */
suspend fun Context.readImage(uri: Uri): PickedImage? = withContext(Dispatchers.IO) {
    runCatching {
        val mime = TAKEN[contentResolver.getType(uri)?.lowercase()]
        val bytes = contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: return@runCatching null
        if (mime != null && bytes.size <= MAX_BYTES) PickedImage(bytes, mime) else asJpeg(uri)
    }.getOrNull()
}

private fun Context.asJpeg(uri: Uri): PickedImage {
    val bitmap = ImageDecoder.decodeBitmap(ImageDecoder.createSource(contentResolver, uri)) { decoder, info, _ ->
        decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
        val scale = MAX_SIDE.toFloat() / maxOf(info.size.width, info.size.height)
        if (scale < 1) decoder.setTargetSize((info.size.width * scale).toInt(), (info.size.height * scale).toInt())
    }
    val output = ByteArrayOutputStream()
    bitmap.compress(Bitmap.CompressFormat.JPEG, QUALITY, output)
    return PickedImage(output.toByteArray(), "image/jpeg")
}
