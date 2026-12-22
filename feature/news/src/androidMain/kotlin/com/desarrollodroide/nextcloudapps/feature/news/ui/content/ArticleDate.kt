package com.desarrollodroide.nextcloudapps.feature.news.ui.content

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.desarrollodroide.nextcloudapps.feature.ui.components.format
import com.desarrollodroide.nextcloudapps.news.R
import kotlin.time.ExperimentalTime
import kotlin.time.Instant
import kotlinx.datetime.TimeZone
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
