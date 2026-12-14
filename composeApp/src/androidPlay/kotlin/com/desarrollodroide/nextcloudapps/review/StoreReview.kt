package com.desarrollodroide.nextcloudapps.review

import android.app.Activity
import com.google.android.gms.tasks.Task
import com.google.android.play.core.review.ReviewManagerFactory
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.suspendCancellableCoroutine

/**
 * The Google Play review dialog (Play Core). Only in the `play` flavor: `fdroid` has the same API
 * doing nothing, so it carries no proprietary code.
 */
internal object StoreReview {

    suspend fun launch(activity: Activity) {
        try {
            val manager = ReviewManagerFactory.create(activity)
            val info = manager.requestReviewFlow().await()
            manager.launchReviewFlow(activity, info).await()
        } catch (e: Exception) {
            // No Play Store, no network or Google's quota exhausted: no harm done, no insisting.
        }
    }

    /**
     * The Play `Task` as a `suspend` function. Without the `review-ktx` library or
     * `kotlinx-coroutines-play-services` for two calls.
     */
    private suspend fun <T> Task<T>.await(): T = suspendCancellableCoroutine { cont ->
        addOnCompleteListener { task ->
            val error = task.exception
            if (error != null) cont.resumeWithException(error) else cont.resume(task.result)
        }
    }
}
