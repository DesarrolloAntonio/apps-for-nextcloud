package com.desarrollodroide.nextcloudapps.review

import android.app.Activity

/**
 * `fdroid` flavor: there is no Google Play or its review dialog, and F-Droid does not allow Play
 * Core. The same API as `play`, doing nothing.
 */
internal object StoreReview {

    @Suppress("UNUSED_PARAMETER")
    suspend fun launch(activity: Activity) = Unit
}
