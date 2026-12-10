package com.desarrollodroide.nextcloudapps.review

import android.app.Activity

/**
 * Variante `fdroid`: no hay Google Play ni su diálogo de valoración, y F-Droid no admite Play Core.
 * La misma API que la de `play`, sin hacer nada.
 */
internal object StoreReview {

    @Suppress("UNUSED_PARAMETER")
    suspend fun launch(activity: Activity) = Unit
}
