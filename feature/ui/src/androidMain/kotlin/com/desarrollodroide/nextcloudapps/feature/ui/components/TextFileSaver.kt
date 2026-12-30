package com.desarrollodroide.nextcloudapps.feature.ui.components

import android.content.Context
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.CreateDocument
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Asks where to keep a file once there is one. The picker of the system needs no permission.
 *
 * @param name null while there is none.
 * @param onKept whether it could be written; null if the user did not want to in the end.
 */
@Composable
fun TextFileSaver(name: String?, text: String?, mimeType: String, onKept: (isSaved: Boolean?) -> Unit) {
    val context = LocalContext.current.applicationContext
    val scope = rememberCoroutineScope()
    val launcher = rememberLauncherForActivityResult(CreateDocument(mimeType)) { uri ->
        if (uri == null || text == null) onKept(null) else scope.launch { onKept(context.writeText(uri, text)) }
    }
    LaunchedEffect(name, text) { if (name != null && text != null) launcher.launch(name) }
}

private suspend fun Context.writeText(uri: Uri, text: String): Boolean = withContext(Dispatchers.IO) {
    runCatching {
        checkNotNull(contentResolver.openOutputStream(uri, "wt")).use { it.write(text.toByteArray()) }
    }.isSuccess
}
