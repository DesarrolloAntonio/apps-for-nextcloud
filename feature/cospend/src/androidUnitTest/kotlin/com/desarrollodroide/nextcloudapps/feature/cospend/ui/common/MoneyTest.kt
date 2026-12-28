package com.desarrollodroide.nextcloudapps.feature.cospend.ui.common

import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import java.util.Locale
import kotlin.test.Test
import kotlin.test.assertEquals

class MoneyTest {

    private val spain = Locale.forLanguageTag("es-ES")

    /** With plain spaces: which one each language uses is not what is looked at here. */
    private fun money(amount: Double, currency: String, locale: Locale = Locale.US, isSigned: Boolean = false) =
        moneyText(amount, currency, isSigned, locale).replace('\u00A0', ' ').replace('\u202F', ' ')

    @Test
    fun `the currency goes where the language puts it`() {
        assertEquals("€1,234.50", money(1234.5, "€"))
        assertEquals("1.234,50 €", money(1234.5, "€", spain).replace("1234", "1.234"))
        assertEquals("EUR 24.50", money(24.5, "EUR"))
        assertEquals("24,50 EUR", money(24.5, "EUR", spain))
    }

    @Test
    fun `the field of the amount has the currency where the amounts do`() {
        listOf(Locale.US, Locale.UK, spain, Locale.GERMANY, Locale.FRANCE, Locale.JAPAN).forEach { locale ->
            assertEquals(money(1.0, "€", locale).startsWith("€"), currencyGoesFirst(locale), locale.toString())
        }
        assertEquals(true to false, currencyGoesFirst(Locale.US) to currencyGoesFirst(spain))
    }

    @Test
    fun `without a currency there is only a number`() {
        assertEquals("24.50", money(24.5, ""))
        assertEquals("24,50", money(24.5, "", spain))
    }

    @Test
    fun `nobody owes a crumb`() {
        assertEquals("€0.00", money(-0.0000001, "€", isSigned = true))
        assertEquals("+€0.01", money(0.0051, "€", isSigned = true))
        assertEquals("-€3.10", money(-3.1, "€", isSigned = true))
        assertEquals("€3.10", money(3.1, "€"))
    }

    @Test
    fun `half a cent goes up`() {
        assertEquals("€229.43", money(229.425, "€"))
        assertEquals("-€11.13", money(-11.125, "€"))
    }

    @Test
    fun `each language has its separator`() {
        assertEquals('.' to ',', decimalSeparator(Locale.US) to decimalSeparator(spain))
    }

    @Test
    fun `the cursor stays where the user is writing`() {
        fun write(text: String, cursor: Int) = cleanAmountInput(TextFieldValue(text, TextRange(cursor)), ',')
        assertEquals(TextFieldValue("64,5", TextRange(4)), write("64,5", 4), "nothing to leave out")
        assertEquals(TextFieldValue("64,535", TextRange(4)), write("64,5.35", 5), "a second separator")
        assertEquals(TextFieldValue("6,435", TextRange(2)), write("6,4,35", 2), "one before the one there was")
        assertEquals(TextFieldValue("6,5", TextRange(2)), write("6.5", 2), "the other separator")
        assertEquals(TextFieldValue("1234,50", TextRange(7)), write("1.234,50", 8), "the one of the thousands")
    }
}
