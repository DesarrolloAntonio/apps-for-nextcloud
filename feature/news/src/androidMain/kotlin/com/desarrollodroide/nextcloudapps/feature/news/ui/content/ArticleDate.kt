package com.desarrollodroide.nextcloudapps.feature.news.ui.content

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.desarrollodroide.nextcloudapps.feature.ui.components.format
import com.desarrollodroide.nextcloudapps.news.R
import kotlin.time.Clock
import kotlin.time.ExperimentalTime
import kotlin.time.Instant
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.number
import kotlinx.datetime.toLocalDateTime

/** Epoch seconds as "12 Jan 2024 at 14:30", in the device's time zone. */
@Composable
internal fun articleDate(epochSeconds: Long): String =
    articleDateAndTime(epochSeconds)
        ?.let { (date, time) -> stringResource(R.string.news_article_date, date, time) }
        .orEmpty()

/** The date comes from the feed, so one that is out of range gives `null`, not a crash. */
@OptIn(ExperimentalTime::class)
internal fun articleDateAndTime(epochSeconds: Long): Pair<String, String>? = try {
    val local = Instant.fromEpochSeconds(epochSeconds).toLocalDateTime(TimeZone.currentSystemDefault())
    val hour = local.hour.toString().padStart(2, '0')
    val minute = local.minute.toString().padStart(2, '0')
    local.date.format("d MMM yyyy") to "$hour:$minute"
} catch (_: Exception) {
    null
}

/** Epoch seconds as "2h ago", "Yesterday" or, from a week on, the date. */
@OptIn(ExperimentalTime::class)
@Composable
internal fun articleAge(epochSeconds: Long): String = when (val age = ArticleAge.of(epochSeconds)) {
    null -> ""
    ArticleAge.JustNow -> stringResource(R.string.news_just_now)
    is ArticleAge.Minutes -> stringResource(R.string.news_minutes_ago, age.count)
    is ArticleAge.Hours -> stringResource(R.string.news_hours_ago, age.count)
    ArticleAge.Yesterday -> stringResource(R.string.news_yesterday)
    is ArticleAge.Days -> stringResource(R.string.news_days_ago, age.count)
    is ArticleAge.ThisYear -> age.date.format("d MMM")
    is ArticleAge.Older -> "${age.date.day}/${age.date.month.number}/${age.date.year}"
}

/** How long ago an article came out, as precise as the list says it. */
internal sealed interface ArticleAge {
    data object JustNow : ArticleAge
    data class Minutes(val count: Int) : ArticleAge
    data class Hours(val count: Int) : ArticleAge
    data object Yesterday : ArticleAge
    data class Days(val count: Int) : ArticleAge
    data class ThisYear(val date: LocalDate) : ArticleAge
    data class Older(val date: LocalDate) : ArticleAge

    @OptIn(ExperimentalTime::class)
    companion object {
        /** The date comes from the feed: one that is out of range gives `null`. */
        fun of(
            epochSeconds: Long,
            now: Instant = Clock.System.now(),
            timeZone: TimeZone = TimeZone.currentSystemDefault()
        ): ArticleAge? = try {
            val instant = Instant.fromEpochSeconds(epochSeconds)
            val published = instant.toLocalDateTime(timeZone)
            val today = now.toLocalDateTime(timeZone)
            val days = (today.date.toEpochDays() - published.date.toEpochDays()).toInt()
            val minutes = (now - instant).inWholeMinutes
            when {
                // Also with a date to come: there are feeds with the clock wrong, or that announce what is scheduled.
                minutes < 1 -> JustNow
                days == 0 && minutes < 60 -> Minutes(minutes.toInt())
                days == 0 -> Hours((minutes / 60).toInt())
                days == 1 -> Yesterday
                days < 7 -> Days(days)
                published.year == today.year -> ThisYear(published.date)
                else -> Older(published.date)
            }
        } catch (_: Exception) {
            null
        }
    }
}
