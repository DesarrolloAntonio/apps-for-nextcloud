package com.desarrollodroide.nextcloudapps.feature.cospend.ui.common

import android.text.format.DateFormat
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import com.desarrollodroide.nextcloudapps.cospend.R
import com.desarrollodroide.nextcloudapps.model.cospend.CospendBill
import com.desarrollodroide.nextcloudapps.model.cospend.CospendLabel
import com.desarrollodroide.nextcloudapps.model.cospend.CospendMember
import com.desarrollodroide.nextcloudapps.model.cospend.CospendProject
import com.desarrollodroide.nextcloudapps.model.cospend.CospendWhom
import com.desarrollodroide.nextcloudapps.model.cospend.whomOf
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import com.desarrollodroide.nextcloudapps.ui.R as UiR

/** The name of a category. The one of the payments between members is the only one that the project does not say. */
@Composable
fun CospendLabel.text(): String =
    if (isReimbursement) stringResource(R.string.cospend_reimbursement) else name

@Composable
fun billName(what: String): String = what.ifBlank { stringResource(R.string.cospend_no_name) }

@Composable
fun memberName(member: CospendMember?, project: CospendProject): String = when {
    member == null -> stringResource(R.string.cospend_someone)
    member.id == project.myMemberId -> stringResource(R.string.cospend_you)
    else -> member.name
}

/** Who paid and for whom: "Marta paid for everyone". */
@Composable
fun whoPaidText(bill: CospendBill, project: CospendProject): String {
    val payer = project.member(bill.payerId)
    val isMine = bill.payerId == project.myMemberId
    val name = memberName(payer, project)
    val owers = bill.owerIds.distinct()
    return when (project.whomOf(bill)) {
        CospendWhom.REIMBURSEMENT -> {
            val to = project.member(owers.single())
            when {
                isMine -> stringResource(R.string.cospend_you_paid_to, memberName(to, project))
                to?.id != null && to.id == project.myMemberId -> stringResource(R.string.cospend_paid_you, name)
                else -> stringResource(R.string.cospend_paid_to, name, memberName(to, project))
            }
        }
        CospendWhom.EVERYONE ->
            if (isMine) stringResource(R.string.cospend_you_paid_for_everyone)
            else stringResource(R.string.cospend_paid_for_everyone, name)
        CospendWhom.SOME -> {
            val whom = whomText(owers, project)
            if (isMine) stringResource(R.string.cospend_you_paid_for, whom)
            else stringResource(R.string.cospend_paid_for, name, whom)
        }
    }
}

/** `you and Marta`, or how many they are. */
@Composable
private fun whomText(owerIds: List<Long>, project: CospendProject): String {
    if (owerIds.size > 2) return pluralStringResource(R.plurals.cospend_people, owerIds.size, owerIds.size)
    val names = owerIds.sortedByDescending { it == project.myMemberId }.map { id ->
        if (id == project.myMemberId) stringResource(R.string.cospend_for_you)
            else memberName(project.member(id), project)
    }
    return when (names.size) {
        0 -> stringResource(R.string.cospend_nobody)
        1 -> names.single()
        else -> stringResource(R.string.cospend_two_people, names[0], names[1])
    }
}

private fun atHome(timestamp: Long): LocalDateTime =
    LocalDateTime.ofInstant(Instant.ofEpochSecond(timestamp), ZoneId.systemDefault())

/** The day of an expense where the device is, as the web shows it. */
fun dayOf(timestamp: Long): LocalDate = atHome(timestamp).toLocalDate()

/** `Today`, `Yesterday`, `Sat, Jul 11` or, from another year, `Sat, Jul 11, 2025`. */
@Composable
fun dayText(day: LocalDate, today: LocalDate = LocalDate.now()): String = when (day) {
    today -> stringResource(UiR.string.common_today)
    today.minusDays(1) -> stringResource(R.string.cospend_yesterday)
    else -> {
        val locale = LocalConfiguration.current.locales[0]
        val parts = if (day.year == today.year) "EEEdMMM" else "EEEdMMMy"
        day.format(DateTimeFormatter.ofPattern(DateFormat.getBestDateTimePattern(locale, parts), locale))
            .replaceFirstChar { it.titlecase(locale) }
    }
}

@Composable
fun momentText(timestamp: Long): String {
    val moment = atHome(timestamp)
    val time = moment.format(DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT))
    return "${dayText(moment.toLocalDate())} · $time"
}

/** The same time of the day in another day. */
fun movedTo(timestamp: Long, day: LocalDate): Long =
    day.atTime(atHome(timestamp).toLocalTime()).atZone(ZoneId.systemDefault()).toEpochSecond()
