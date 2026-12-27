package com.desarrollodroide.nextcloudapps.feature.deck.ui.adaptive

import android.content.ClipboardManager
import android.content.Context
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
