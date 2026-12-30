package com.desarrollodroide.nextcloudapps.feature.tripbook.ui.common

import android.icu.text.DateIntervalFormat
import android.icu.util.DateInterval
import android.icu.util.TimeZone
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import com.desarrollodroide.nextcloudapps.feature.ui.components.ExpressiveAccent
import com.desarrollodroide.nextcloudapps.feature.ui.components.format
import com.desarrollodroide.nextcloudapps.model.tripbook.TripDay
import com.desarrollodroide.nextcloudapps.model.tripbook.TripFigures
import com.desarrollodroide.nextcloudapps.model.tripbook.TripLeg
import com.desarrollodroide.nextcloudapps.model.tripbook.TripStop
import com.desarrollodroide.nextcloudapps.tripbook.R
import kotlinx.datetime.LocalDate
import java.util.Locale

private val DAY_ACCENTS = listOf(
    ExpressiveAccent.Coral, ExpressiveAccent.Sky, ExpressiveAccent.Sage,
    ExpressiveAccent.Lilac, ExpressiveAccent.Gold, ExpressiveAccent.Rose
)

/**
 * The colour of a day, the same one in its chip, its stops, its way and its pins. From the seventh on they repeat: that
 * is why the number of the day always goes with it.
 */
fun dayAccent(number: Int): ExpressiveAccent = DAY_ACCENTS[(number - 1).coerceAtLeast(0) % DAY_ACCENTS.size]

/** `Jul 10 – 13, 2026`, as each language writes it. Null without dates. */
fun dateRangeText(first: String?, last: String?): String? {
    val from = parse(first ?: last) ?: return null
    val to = parse(last ?: first)?.takeIf { it >= from } ?: from
    val format = DateIntervalFormat.getInstance("yMMMd", Locale.getDefault()).apply { timeZone = TimeZone.GMT_ZONE }
    return format.format(DateInterval(from.millis, to.millis))
}

private val LocalDate.millis: Long get() = toEpochDays() * MILLIS_PER_DAY

private const val MILLIS_PER_DAY = 86_400_000L

private fun parse(date: String?): LocalDate? = date?.let { runCatching { LocalDate.parse(it) }.getOrNull() }

/** `Fri 10`. */
@Composable
fun TripDay.shortText(): String =
    parse(date)?.format("EEE d") ?: stringResource(R.string.tripbook_no_date)

/** `Fri, Jul 10`. */
@Composable
fun TripDay.longText(): String =
    parse(date)?.let { android.text.format.DateFormat.getBestDateTimePattern(Locale.getDefault(), "EEEMMMd").let(it::format) }
        ?: stringResource(R.string.tripbook_no_date)

/** What the stop is called: its name, the one of its place or its number. */
@Composable
fun TripStop.title(): String =
    stop.name?.takeIf { it.isNotBlank() } ?: place?.name ?: stringResource(R.string.tripbook_stop_number, number)

/** `9:30 – 11:45`, or one hour if the photos are of the same minute. */
fun TripStop.hoursText(): String? {
    val from = firstHour ?: return null
    val to = lastHour
    return if (to == null || to == from) from else "$from – $to"
}

@Composable
fun TripLeg.text(): String {
    val distance = distanceText(distanceM)
    val duration = durationS
    // As the crow flies it is shorter than the way there is: it is said to be about that.
    if (isEstimate || duration == null) return stringResource(R.string.tripbook_about, distance)
    return "$distance · ${durationText(duration)}"
}

/** Only what there is to say of a trip, each figure with its unit. */
@Composable
fun TripFigures.texts(): List<Pair<String, String>> = buildList {
    if (days > 0) add("$days" to pluralStringResource(R.plurals.tripbook_days, days))
    distanceM?.let { metres ->
        val text = distanceText(metres)
        add(
            if (isEstimate) stringResource(R.string.tripbook_about, text) to stringResource(R.string.tripbook_in_a_line)
            else text to stringResource(R.string.tripbook_by_road)
        )
    }
    if (stops > 0) add("$stops" to pluralStringResource(R.plurals.tripbook_stops, stops))
    if (photos > 0) add("$photos" to pluralStringResource(R.plurals.tripbook_photos, photos))
}
