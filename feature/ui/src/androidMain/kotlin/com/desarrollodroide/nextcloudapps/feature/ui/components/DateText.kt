package com.desarrollodroide.nextcloudapps.feature.ui.components

import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlinx.datetime.LocalDate
import kotlinx.datetime.toJavaLocalDate

/** The date with a [java.time] pattern, and the names of the months in the language of the device. */
fun LocalDate.format(pattern: String): String =
    toJavaLocalDate().format(DateTimeFormatter.ofPattern(pattern, Locale.getDefault()))
