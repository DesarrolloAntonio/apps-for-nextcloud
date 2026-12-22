package com.desarrollodroide.nextcloudapps.feature.ui.components

import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale
import kotlinx.datetime.LocalDate
import kotlinx.datetime.toJavaLocalDate

/** The date with a [java.time] pattern, and the names of the months in the language of the device. */
fun LocalDate.format(pattern: String): String =
    toJavaLocalDate().format(DateTimeFormatter.ofPattern(pattern, Locale.getDefault()))

/** The date as it is written in the language of the device: "Oct 18, 2026" in English, "18 oct 2026" in Spanish. */
fun LocalDate.localized(): String =
    toJavaLocalDate().format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(Locale.getDefault()))
