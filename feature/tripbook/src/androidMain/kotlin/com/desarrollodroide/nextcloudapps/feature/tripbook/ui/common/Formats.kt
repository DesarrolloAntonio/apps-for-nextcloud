package com.desarrollodroide.nextcloudapps.feature.tripbook.ui.common

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.core.net.toUri
import com.desarrollodroide.nextcloudapps.feature.ui.components.localized
import com.desarrollodroide.nextcloudapps.model.tripbook.PlaceTravel
import com.desarrollodroide.nextcloudapps.tripbook.R
import kotlinx.datetime.LocalDate
import java.text.NumberFormat
import kotlin.math.roundToInt

/** `1 h 27 min`. */
@Composable
fun durationText(seconds: Int): String {
    val minutes = (seconds / SECONDS_PER_MINUTE.toDouble()).roundToInt().coerceAtLeast(1)
    val hours = minutes / MINUTES_PER_HOUR
    val rest = minutes % MINUTES_PER_HOUR
    return when {
        hours == 0 -> stringResource(R.string.tripbook_minutes, rest)
        rest == 0 -> stringResource(R.string.tripbook_hours, hours)
        else -> stringResource(R.string.tripbook_hours_and_minutes, hours, rest)
    }
}

/** `850 m`, `4.2 km` or `116 km`. */
@Composable
fun distanceText(metres: Int): String {
    if (metres < METRES_PER_KM) return stringResource(R.string.tripbook_metres, metres)
    val km = metres / METRES_PER_KM.toDouble()
    val format = NumberFormat.getInstance().apply { maximumFractionDigits = if (km < NEAR_KM) 1 else 0 }
    return stringResource(R.string.tripbook_kilometres, format.format(km))
}

@Composable
fun travelText(travel: PlaceTravel): String? {
    val seconds = travel.durationS ?: return null
    val metres = travel.distanceM ?: return null
    return if (travel.isKnown) "${durationText(seconds)} · ${distanceText(metres)}" else null
}

@Composable
fun placeCountText(count: Int): String = pluralStringResource(R.plurals.tripbook_places_count, count, count)

/** A date of the server (`YYYY-MM-DD`) as it is written in the language of the device. */
fun dateText(date: String): String = runCatching { LocalDate.parse(date).localized() }.getOrDefault(date)

/** Opens [latitude], [longitude] in the maps app the user has chosen. */
fun Context.openInMaps(latitude: Double, longitude: Double, name: String) {
    val position = "$latitude,$longitude"
    openOutside("geo:$position?q=$position(${Uri.encode(name)})".toUri())
}

/** Without an app for it there is nothing to open, and nothing breaks. */
fun Context.openOutside(uri: Uri) {
    runCatching { startActivity(Intent(Intent.ACTION_VIEW, uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
}

private const val SECONDS_PER_MINUTE = 60
private const val MINUTES_PER_HOUR = 60
private const val METRES_PER_KM = 1000
private const val NEAR_KM = 10
