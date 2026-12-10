package com.desarrollodroide.nextcloudapps.review

import android.app.Activity
import com.google.android.gms.tasks.Task
import com.google.android.play.core.review.ReviewManagerFactory
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.suspendCancellableCoroutine

/**
 * El diálogo de valoración de Google Play (Play Core). Sólo en la variante `play`: la `fdroid` tiene
 * la misma API sin hacer nada, para no llevar código propietario.
 */
internal object StoreReview {

    suspend fun launch(activity: Activity) {
        try {
            val manager = ReviewManagerFactory.create(activity)
            val info = manager.requestReviewFlow().await()
            manager.launchReviewFlow(activity, info).await()
        } catch (e: Exception) {
            // Sin Play Store, sin red o con la cuota de Google agotada: no pasa nada, no se insiste.
        }
    }

    /**
     * El `Task` de Play como `suspend`. Sin la librería `review-ktx` ni `kotlinx-coroutines-play-services`
     * para dos llamadas.
     */
    private suspend fun <T> Task<T>.await(): T = suspendCancellableCoroutine { cont ->
        addOnCompleteListener { task ->
            val error = task.exception
            if (error != null) cont.resumeWithException(error) else cont.resume(task.result)
        }
    }
}
