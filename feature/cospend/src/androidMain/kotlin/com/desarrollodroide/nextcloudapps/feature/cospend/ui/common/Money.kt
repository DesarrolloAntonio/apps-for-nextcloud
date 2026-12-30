package com.desarrollodroide.nextcloudapps.feature.cospend.ui.common

import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import com.desarrollodroide.nextcloudapps.model.cospend.cleanAmountInput
import com.desarrollodroide.nextcloudapps.model.cospend.isSettled
import java.math.RoundingMode
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.text.NumberFormat
import java.util.Locale

private const val NO_BREAK_SPACE = '\u00A0'
private const val DECIMALS = 2

/**
 * An amount with the currency of its project, where the language of the device puts it: `€24.50` or `24,50 €`.
 *
 * @param currency as someone wrote it in the project: a symbol, a code, or nothing.
 * @param isSigned with a plus when it is above zero.
 */
fun moneyText(
    amount: Double,
    currency: String,
    isSigned: Boolean = false,
    locale: Locale = Locale.getDefault()
): String {
    val format = NumberFormat.getCurrencyInstance(locale) as DecimalFormat
    // A code before the amount needs some air; a symbol does not.
    val needsAir = format.goesFirst && currency.lastOrNull()?.isLetter() == true
    val symbol = if (needsAir) "$currency$NO_BREAK_SPACE" else currency
    format.decimalFormatSymbols = format.decimalFormatSymbols.apply { currencySymbol = symbol }
    format.minimumFractionDigits = DECIMALS
    format.maximumFractionDigits = DECIMALS
    // As the web does, which is where the others look.
    format.roundingMode = RoundingMode.HALF_UP
    // Adding up leaves crumbs, and nobody owes -0.00.
    val value = if (amount.isSettled) 0.0 else amount
    val text = format.format(value).trim { it.isWhitespace() || it == NO_BREAK_SPACE }
    return if (isSigned && value > 0) "+$text" else text
}

/** Whether the language of the device writes `€24.50`, and not `24,50 €`. */
fun currencyGoesFirst(locale: Locale = Locale.getDefault()): Boolean =
    (NumberFormat.getCurrencyInstance(locale) as DecimalFormat).goesFirst

private val DecimalFormat.goesFirst: Boolean get() = toPattern().startsWith('¤')

/** The one that amounts are written with in the language of the device. */
fun decimalSeparator(locale: Locale = Locale.getDefault()): Char =
    DecimalFormatSymbols.getInstance(locale).decimalSeparator

/** What the user writes in the field of the amount: what is left out does not take the cursor with it. */
fun cleanAmountInput(value: TextFieldValue, separator: Char = decimalSeparator()): TextFieldValue {
    val text = cleanAmountInput(value.text, separator)
    if (text == value.text) return value
    val beforeCursor = cleanAmountInput(value.text, separator, end = value.selection.end)
    return TextFieldValue(text, TextRange(beforeCursor.length))
}
