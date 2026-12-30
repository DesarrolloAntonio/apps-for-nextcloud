package com.desarrollodroide.nextcloudapps.feature.tripbook.ui.trips

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.desarrollodroide.nextcloudapps.domain.usecase.tripbook.TravelSummary
import com.desarrollodroide.nextcloudapps.domain.usecase.tripbook.TravelYear
import com.desarrollodroide.nextcloudapps.domain.usecase.tripbook.TripRanking
import com.desarrollodroide.nextcloudapps.domain.usecase.tripbook.rankedBy
import com.desarrollodroide.nextcloudapps.domain.usecase.tripbook.travelCalendar
import com.desarrollodroide.nextcloudapps.domain.usecase.tripbook.travelSummary
import com.desarrollodroide.nextcloudapps.feature.tripbook.ui.common.distanceText
import com.desarrollodroide.nextcloudapps.feature.tripbook.ui.places.AppChip
import com.desarrollodroide.nextcloudapps.model.tripbook.TripDetails
import com.desarrollodroide.nextcloudapps.tripbook.R
import java.time.Month
import java.time.format.TextStyle
import java.util.Locale

/** What the trips add up to: in all, or in a year. */
@Composable
fun TripsSummaryContent(
    trips: List<TripDetails>,
    onTripClick: (String) -> Unit,
    /** What the bars cover. */
    covered: PaddingValues,
    modifier: Modifier = Modifier,
) {
    val calendar = remember(trips) { trips.travelCalendar() }
    var chosenYear by rememberSaveable { mutableStateOf<Int?>(null) }
    // Its last trip can go while it is chosen.
    val year = chosenYear?.takeIf { chosen -> calendar.any { it.year == chosen } }
    var ranking by rememberSaveable { mutableStateOf(TripRanking.DISTANCE) }
    val summary = remember(trips, year) { trips.travelSummary(year) }
    val ranked = remember(summary, ranking) { summary.trips.rankedBy(ranking) }
    val most = ranked.maxOfOrNull { it.amount(ranking) } ?: 0

    LazyColumn(
        contentPadding = PaddingValues(
            start = 16.dp, end = 16.dp,
            top = covered.calculateTopPadding() + 8.dp, bottom = covered.calculateBottomPadding() + 16.dp
        ),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = modifier.fillMaxSize().testTag("tb_trips_summary")
    ) {
        if (calendar.size > 1) {
            item(key = "years") {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())
                ) {
                    AppChip(stringResource(R.string.tripbook_all_time), year == null, { chosenYear = null })
                    calendar.forEach { row ->
                        AppChip(
                            "${row.year}", year == row.year, { chosenYear = row.year },
                            Modifier.testTag("tb_summary_${row.year}")
                        )
                    }
                }
            }
        }
        item(key = "totals") { Totals(summary) }
        if (calendar.isNotEmpty()) {
            item(key = "calendar") { Calendar(calendar, year, summary) { chosenYear = it.takeIf { it != year } } }
        }
        item(key = "ranking") {
            Column(Modifier.padding(top = 12.dp)) {
                Title(stringResource(R.string.tripbook_your_trips))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 4.dp)) {
                    TripRanking.entries.forEach {
                        val label = when (it) {
                            TripRanking.DISTANCE -> R.string.tripbook_by_distance
                            TripRanking.DAYS -> R.string.tripbook_by_days
                            TripRanking.PHOTOS -> R.string.tripbook_by_photos
                        }
                        AppChip(
                            stringResource(label), ranking == it, { ranking = it },
                            Modifier.testTag("tb_ranking_${it.name.lowercase()}")
                        )
                    }
                }
            }
        }
        items(ranked, key = { it.trip.id }) { trip ->
            RankedTrip(trip, trip.amountText(ranking), trip.amount(ranking), most, Modifier.animateItem()) {
                onTripClick(trip.trip.id)
            }
        }
    }
}

@Composable
private fun Title(text: String) = Text(
    text,
    style = MaterialTheme.typography.titleLarge,
    fontWeight = FontWeight.Bold,
    modifier = Modifier.semantics { heading() }
)

@Composable
private fun Totals(summary: TravelSummary) = Column(
    Modifier
        .fillMaxWidth()
        .background(MaterialTheme.colorScheme.primaryContainer, RoundedCornerShape(28.dp))
        .padding(20.dp)
        .semantics(mergeDescendants = true) {}
        .testTag("tb_summary_totals")
) {
    Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
            "${summary.days}",
            style = MaterialTheme.typography.displayMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onPrimaryContainer,
            modifier = Modifier.alignByBaseline()
        )
        Text(
            pluralStringResource(R.plurals.tripbook_days_travelled, summary.days),
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onPrimaryContainer,
            modifier = Modifier.alignByBaseline()
        )
    }
    val distance = distanceText(summary.distanceM).takeIf { summary.distanceM > 0 }
    val parts = listOfNotNull(
        pluralStringResource(R.plurals.tripbook_trips_count, summary.trips.size, summary.trips.size),
        if (summary.isEstimate && distance != null) stringResource(R.string.tripbook_about, distance) else distance,
        pluralStringResource(R.plurals.tripbook_stops_count, summary.stops, summary.stops).takeIf { summary.stops > 0 },
        pluralStringResource(R.plurals.tripbook_photos_count, summary.photos, summary.photos).takeIf { summary.photos > 0 }
    )
    Text(
        parts.joinToString(" · "),
        style = MaterialTheme.typography.bodyLarge,
        color = MaterialTheme.colorScheme.onPrimaryContainer
    )
}

/** The months of each year, darker with more days. */
@Composable
private fun Calendar(years: List<TravelYear>, chosen: Int?, summary: TravelSummary, onYearClick: (Int) -> Unit) = Column(
    verticalArrangement = Arrangement.spacedBy(6.dp),
    modifier = Modifier.fillMaxWidth().padding(top = 12.dp)
) {
    val scheme = MaterialTheme.colorScheme
    val locale = LocalLocale.current.platformLocale
    val most = years.maxOf { it.daysByMonth.max() }.coerceAtLeast(1)
    Title(stringResource(R.string.tripbook_when_you_travelled))
    Row(horizontalArrangement = Arrangement.spacedBy(3.dp), modifier = Modifier.clearAndSetSemantics { }) {
        Box(Modifier.width(YEAR_WIDTH))
        Month.entries.forEach { month ->
            Text(
                month.getDisplayName(TextStyle.NARROW_STANDALONE, locale),
                style = MaterialTheme.typography.labelSmall,
                color = scheme.onSurfaceVariant,
                modifier = Modifier.weight(1f).padding(start = 2.dp)
            )
        }
    }
    years.forEach { row ->
        val isFaded = chosen != null && chosen != row.year
        val spoken = row.daysByMonth.mapIndexedNotNull { index, days ->
            if (days == 0) null else "${monthName(index + 1, locale)}: ${pluralStringResource(R.plurals.tripbook_days_count, days, days)}"
        }.joinToString(", ", prefix = "${row.year}. ")
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(3.dp),
            modifier = Modifier
                .clip(RoundedCornerShape(8.dp))
                .clickable(role = Role.Button) { onYearClick(row.year) }
                .heightIn(min = 48.dp)
                .clearAndSetSemantics { contentDescription = spoken }
        ) {
            Text("${row.year}", style = MaterialTheme.typography.labelLarge, modifier = Modifier.width(YEAR_WIDTH))
            row.daysByMonth.forEach { days ->
                val strength = if (days == 0) 0f else 0.3f + 0.7f * days / most
                val color = if (days == 0) scheme.surfaceContainerHigh else scheme.primary.copy(alpha = strength)
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .weight(1f)
                        .height(28.dp)
                        .background(if (isFaded) color.copy(alpha = color.alpha * 0.35f) else color, RoundedCornerShape(6.dp))
                ) {
                    if (days > 0) {
                        Text(
                            "$days",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (strength > 0.6f && !isFaded) scheme.onPrimary else scheme.onSurface
                        )
                    }
                }
            }
        }
    }
    if (summary.busiestMonths.isNotEmpty()) {
        val days = summary.busiestMonthDays
        val months = summary.busiestMonths.map { monthName(it, locale) }.joinToString(", ")
        Text(
            pluralStringResource(R.plurals.tripbook_busiest_month, days, months, days),
            style = MaterialTheme.typography.bodyMedium,
            color = scheme.onSurfaceVariant
        )
    }
}

@Composable
private fun RankedTrip(
    trip: TripDetails,
    amount: String?,
    value: Int,
    most: Int,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) = Column(
    verticalArrangement = Arrangement.spacedBy(6.dp),
    modifier = modifier
        .fillMaxWidth()
        .clip(RoundedCornerShape(16.dp))
        .clickable(role = Role.Button, onClick = onClick)
        .padding(vertical = 8.dp, horizontal = 4.dp)
        .testTag("tb_ranked_${trip.trip.id}")
) {
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(
            trip.trip.name,
            style = MaterialTheme.typography.titleMedium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        Text(amount.orEmpty(), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
    }
    Box(Modifier.fillMaxWidth().height(6.dp).background(MaterialTheme.colorScheme.surfaceContainerHigh, CircleShape)) {
        if (value > 0) {
            Box(
                Modifier
                    .fillMaxWidth(value.toFloat() / most)
                    .height(6.dp)
                    .background(MaterialTheme.colorScheme.primary, CircleShape)
            )
        }
    }
}

private fun TripDetails.amount(ranking: TripRanking): Int = when (ranking) {
    TripRanking.DISTANCE -> figures.distanceM ?: 0
    TripRanking.DAYS -> figures.days
    TripRanking.PHOTOS -> figures.photos
}

@Composable
private fun TripDetails.amountText(ranking: TripRanking): String? = when (ranking) {
    TripRanking.DISTANCE -> figures.distanceM?.let { distanceText(it) }
    TripRanking.DAYS -> pluralStringResource(R.plurals.tripbook_days_count, figures.days, figures.days)
    TripRanking.PHOTOS -> pluralStringResource(R.plurals.tripbook_photos_count, figures.photos, figures.photos)
}

private fun monthName(month: Int, locale: Locale): String = Month.of(month).getDisplayName(TextStyle.FULL_STANDALONE, locale)

private val YEAR_WIDTH = 44.dp
