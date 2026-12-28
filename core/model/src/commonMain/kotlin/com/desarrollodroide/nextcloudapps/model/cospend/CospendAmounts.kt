package com.desarrollodroide.nextcloudapps.model.cospend

import kotlin.math.abs

/*
 * How an amount is written in a field and read from it. The decimal separator is the one of the language of the device,
 * which only each platform knows.
 */

private const val HALF_CENT = 0.005
private const val DECIMALS = 2
private const val GROUP = 3

/** The Arabic one is another. */
private const val SEPARATORS = ".,\u066B"

/** Less than half a cent is what adding up leaves, and not a debt. Neither has anything to settle who is not there. */
val Double?.isSettled: Boolean get() = this == null || abs(this) < HALF_CENT

/** An amount as it is written in a field: without its currency and without grouping. */
fun amountInput(amount: Double?, separator: Char): String {
    if (amount == null) return ""
    val (whole, decimals) = amount.inDigits()
    val sign = if (amount < 0) "-" else ""
    return if (decimals.isEmpty()) "$sign$whole" else "$sign$whole$separator${decimals.padEnd(DECIMALS, '0')}"
}

/** What goes before and after the point. Large and small numbers become `1.0E7` and `1.0E-5` when they are a text. */
private fun Double.inDigits(): Pair<String, String> {
    val text = abs(this).toString().uppercase()
    val number = text.substringBefore('E')
    val digits = number.replace(".", "")
    val point = number.substringBefore('.').length + text.substringAfter('E', "0").toInt()
    val whole = digits.take(point.coerceAtLeast(0)).padEnd(point.coerceAtLeast(0), '0').trimStart('0')
    val decimals = "0".repeat((-point).coerceAtLeast(0)) + digits.drop(point.coerceAtLeast(0))
    return whole.ifEmpty { "0" } to decimals.trimEnd('0')
}

/**
 * What the user writes in the field of the amount, without what cannot be there.
 *
 * @param end only what is left of the text up to here, which is where the cursor goes.
 */
fun cleanAmountInput(text: String, separator: Char, end: Int = text.length): String {
    val point = decimalPointIn(text)
    return buildString {
        text.take(end).forEachIndexed { index, char ->
            when {
                char.isDigit() -> append(char.digitToInt().digitToChar())
                char == '-' && index == 0 -> append(char)
                index == point -> append(separator)
            }
        }
    }
}

/**
 * Where the decimals of [text] start, or -1 if it has none.
 *
 * The keyboards give a point or a comma whatever the language: the first one is it, and any other is left out. Except
 * in what is pasted with its thousands apart, like the 1.234,50 of a bank.
 */
private fun decimalPointIn(text: String): Int {
    val marks = text.indices.filter { text[it] in SEPARATORS }
    if (marks.size < 2) return marks.firstOrNull() ?: -1
    val hasDecimals = text[marks.last()] != text[marks.first()]
    val thousands = if (hasDecimals) marks.dropLast(1) else marks
    fun digits(from: Int, until: Int) = text.substring(from, until).count { it.isDigit() }
    val isGrouped = thousands.all { text[it] == text[marks.first()] } &&
        digits(0, marks.first()) in 1..GROUP &&
        thousands.all { mark -> digits(mark + 1, marks.firstOrNull { it > mark } ?: text.length) == GROUP }
    return if (!isGrouped) marks.first() else if (hasDecimals) marks.last() else -1
}

/** Null if there is no number yet. */
fun parseAmount(text: String): Double? =
    text.map { if (it in SEPARATORS) '.' else it }.joinToString("").toDoubleOrNull()
