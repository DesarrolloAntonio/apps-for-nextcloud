package com.desarrollodroide.nextcloudapps.review

import android.app.Activity
import android.content.Context
import com.google.android.gms.tasks.Task
import com.google.android.play.core.review.ReviewManagerFactory
import java.time.LocalDate
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.suspendCancellableCoroutine

/**
 * Lo que hace falta recordar para decidir si se pide la valoración. Los días son *epoch days*
 * (`LocalDate.toEpochDay()`), así que «otro día» es otro día de calendario y no 24 horas.
 */
internal data class ReviewState(
    val firstUseEpochDay: Long = NEVER,
    val lastUseEpochDay: Long = NEVER,
    /** En cuántos días distintos se ha abierto la app. */
    val usageDays: Int = 0,
    /** La versión en la que ya se pidió. Una vez por versión como mucho. */
    val lastAskedVersion: String? = null
) {
    companion object {
        const val NEVER = -1L
    }
}

/**
 * **Cuándo** pedir la valoración de Play (PROMOTION_PLAN §4, 0.6). Pura, para poder probarla sin
 * dispositivo.
 *
 * La regla: quien lleva al menos [MIN_DAYS_SINCE_FIRST_USE] días con la app y la ha abierto en
 * [MIN_USAGE_DAYS] días distintos ya sabe si le sirve; a quien la acaba de instalar no se le
 * pregunta. Y nunca dos veces en la misma versión. Google además limita por su cuenta cuántas veces
 * sale el diálogo, y no dice si salió: por eso se apunta la versión al lanzarlo, no al verlo.
 */
internal object ReviewPolicy {
    const val MIN_DAYS_SINCE_FIRST_USE = 7
    const val MIN_USAGE_DAYS = 5

    /**
     * Apunta un uso hoy. Sólo cuenta un día nuevo si es **posterior** al último: con el reloj
     * hacia atrás (cambio de hora a mano, viaje) no se inflan los días.
     */
    fun recordUse(state: ReviewState, todayEpochDay: Long): ReviewState = when {
        state.firstUseEpochDay == ReviewState.NEVER -> state.copy(
            firstUseEpochDay = todayEpochDay,
            lastUseEpochDay = todayEpochDay,
            usageDays = 1
        )
        todayEpochDay > state.lastUseEpochDay -> state.copy(
            lastUseEpochDay = todayEpochDay,
            usageDays = state.usageDays + 1
        )
        else -> state
    }

    fun shouldAsk(state: ReviewState, todayEpochDay: Long, versionName: String): Boolean =
        state.firstUseEpochDay != ReviewState.NEVER &&
            todayEpochDay - state.firstUseEpochDay >= MIN_DAYS_SINCE_FIRST_USE &&
            state.usageDays >= MIN_USAGE_DAYS &&
            state.lastAskedVersion != versionName
}

/**
 * La parte con Android: guarda [ReviewState] en unas `SharedPreferences` propias y lanza el
 * diálogo de Play ([ReviewManagerFactory]). No manda nada al desarrollador: el diálogo es de Google
 * y la valoración va a la ficha de Play.
 *
 * Fuera de una instalación desde Play (debug, sideload) el diálogo simplemente no sale.
 */
class InAppReviewPrompter(context: Context) {

    private val appContext = context.applicationContext
    private val prefs = appContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    /** Llamarlo cada vez que la app pasa a primer plano. */
    fun recordUse(today: Long = LocalDate.now().toEpochDay()) {
        save(ReviewPolicy.recordUse(load(), today))
    }

    /**
     * Si toca, lanza el diálogo. Llamarlo en un momento tranquilo (al volver a Home), nunca a
     * mitad de una edición ni justo después de un error.
     */
    suspend fun maybeAsk(activity: Activity, today: Long = LocalDate.now().toEpochDay()) {
        val version = versionName() ?: return
        val state = load()
        if (!ReviewPolicy.shouldAsk(state, today, version)) return
        save(state.copy(lastAskedVersion = version))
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

    private fun versionName(): String? = try {
        appContext.packageManager.getPackageInfo(appContext.packageName, 0).versionName
    } catch (e: Exception) {
        null
    }

    private fun load() = ReviewState(
        firstUseEpochDay = prefs.getLong(KEY_FIRST, ReviewState.NEVER),
        lastUseEpochDay = prefs.getLong(KEY_LAST, ReviewState.NEVER),
        usageDays = prefs.getInt(KEY_DAYS, 0),
        lastAskedVersion = prefs.getString(KEY_ASKED, null)
    )

    private fun save(state: ReviewState) {
        prefs.edit()
            .putLong(KEY_FIRST, state.firstUseEpochDay)
            .putLong(KEY_LAST, state.lastUseEpochDay)
            .putInt(KEY_DAYS, state.usageDays)
            .putString(KEY_ASKED, state.lastAskedVersion)
            .apply()
    }

    private companion object {
        const val PREFS = "in_app_review"
        const val KEY_FIRST = "first_use_epoch_day"
        const val KEY_LAST = "last_use_epoch_day"
        const val KEY_DAYS = "usage_days"
        const val KEY_ASKED = "last_asked_version"
    }
}
