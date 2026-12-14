package com.desarrollodroide.nextcloudapps.review

import android.app.Activity
import android.content.Context
import androidx.core.content.edit
import java.time.LocalDate

/**
 * What has to be remembered to decide whether to ask for a review. Days are *epoch days*
 * (`LocalDate.toEpochDay()`), so "another day" means another calendar day, not 24 hours.
 */
internal data class ReviewState(
    val firstUseEpochDay: Long = NEVER,
    val lastUseEpochDay: Long = NEVER,
    /** On how many different days the app has been opened. */
    val usageDays: Int = 0,
    /** The version for which the review was already requested. At most once per version. */
    val lastAskedVersion: String? = null
) {
    companion object {
        const val NEVER = -1L
    }
}

/**
 * **When** to ask for the Play review. Pure, so it can be tested without a device.
 *
 * The rule: someone who has had the app for at least [MIN_DAYS_SINCE_FIRST_USE] days and opened it
 * on [MIN_USAGE_DAYS] different days already knows whether it is useful to them; someone who has
 * just installed it is not asked. And never twice in the same version. Google also limits on its
 * own how many times the dialog is shown, and does not say whether it was shown: that is why the
 * version is recorded when launching it, not when seeing it.
 */
internal object ReviewPolicy {
    const val MIN_DAYS_SINCE_FIRST_USE = 7
    const val MIN_USAGE_DAYS = 5

    /**
     * Records a use today. A new day only counts if it is **later** than the last one: with the
     * clock set backwards (manual time change, travel) the days are not inflated.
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
 * The Android part: stores [ReviewState] in its own `SharedPreferences` and launches the store
 * dialog ([StoreReview]). It sends nothing to the developer: the dialog belongs to Google and the
 * rating goes to the Play listing.
 *
 * Outside a Play install (debug, sideload) the dialog simply does not show, and in the `fdroid`
 * flavor [StoreReview] does nothing.
 */
class InAppReviewPrompter(context: Context) {

    private val appContext = context.applicationContext
    private val prefs = appContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    /** Call it every time the app comes to the foreground. */
    fun recordUse(today: Long = LocalDate.now().toEpochDay()) {
        save(ReviewPolicy.recordUse(load(), today))
    }

    /**
     * Launches the dialog if it is due. Call it at a calm moment (when coming back to Home), never
     * in the middle of an edit or right after an error.
     */
    suspend fun maybeAsk(activity: Activity, today: Long = LocalDate.now().toEpochDay()) {
        val version = versionName() ?: return
        val state = load()
        if (!ReviewPolicy.shouldAsk(state, today, version)) return
        save(state.copy(lastAskedVersion = version))
        StoreReview.launch(activity)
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
        prefs.edit {
            putLong(KEY_FIRST, state.firstUseEpochDay)
            putLong(KEY_LAST, state.lastUseEpochDay)
            putInt(KEY_DAYS, state.usageDays)
            putString(KEY_ASKED, state.lastAskedVersion)
        }
    }

    private companion object {
        const val PREFS = "in_app_review"
        const val KEY_FIRST = "first_use_epoch_day"
        const val KEY_LAST = "last_use_epoch_day"
        const val KEY_DAYS = "usage_days"
        const val KEY_ASKED = "last_asked_version"
    }
}
