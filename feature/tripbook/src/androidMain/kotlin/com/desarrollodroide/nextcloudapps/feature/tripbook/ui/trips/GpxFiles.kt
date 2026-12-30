package com.desarrollodroide.nextcloudapps.feature.tripbook.ui.trips

import android.content.Context
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.OpenDocument
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalContext
import com.desarrollodroide.nextcloudapps.feature.tripbook.ui.models.GpxFile
import com.desarrollodroide.nextcloudapps.feature.ui.components.TextFileSaver
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Asks where to keep the [file] once there is one. */
@Composable
internal fun GpxSaver(file: GpxFile?, onKept: (isSaved: Boolean?) -> Unit) =
    TextFileSaver(file?.name, file?.text, "application/gpx+xml", onKept)

/** Opens the picker of the system for a file, and gives its text. Null if it cannot be read. */
@Composable
internal fun rememberGpxPicker(onRead: (String?) -> Unit): () -> Unit {
    val context = LocalContext.current.applicationContext
    val scope = rememberCoroutineScope()
    val launcher = rememberLauncherForActivityResult(OpenDocument()) { uri ->
        if (uri != null) scope.launch { onRead(context.readText(uri)) }
    }
    // Any file: many devices do not know what a GPX is, and would show it as not to be chosen.
    return { launcher.launch(arrayOf("*/*")) }
}

private suspend fun Context.readText(uri: Uri): String? = withContext(Dispatchers.IO) {
    runCatching {
        checkNotNull(contentResolver.openInputStream(uri)).use { input ->
            // Whatever is chosen does not go whole into the memory: one more than fits is enough to know.
            input.reader().buffered().use { reader ->
                val chars = CharArray(MAX_CHARS + 1)
                var size = 0
                while (size < chars.size) {
                    val read = reader.read(chars, size, chars.size - size)
                    if (read < 0) break
                    size += read
                }
                String(chars, 0, size)
            }
        }
    }.getOrNull()
}

/** What the server takes. */
private const val MAX_CHARS = 2_000_000
