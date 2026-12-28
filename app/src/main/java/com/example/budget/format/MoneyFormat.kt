package com.example.budget.format

import java.math.RoundingMode
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.util.Locale

/**
 * Money as it is shown everywhere in the app: "97 248,66". Amounts themselves are unsigned;
 * signs come from string resources such as [com.example.budget.R.string.money_expense].
 * Not thread-safe: called from the main thread only.
 */
object MoneyFormat {
    /** Non-breaking space, so a number never wraps between groups. */
    private const val GROUPING_SEPARATOR = '\u00A0'

    private val formatter = DecimalFormat("#,##0.00", DecimalFormatSymbols(Locale("ru", "RU")).apply {
        groupingSeparator = GROUPING_SEPARATOR
        decimalSeparator = ','
    }).apply {
        roundingMode = RoundingMode.HALF_UP
    }

    fun format(amount: Double): String = formatter.format(amount)

    /** Amount with an explicit sign in front: "+1 000,00" or "−1 000,00". */
    fun formatSigned(amount: Double): String = when {
        amount < 0.0 -> "−${formatter.format(-amount)}"
        amount > 0.0 -> "+${formatter.format(amount)}"
        else -> formatter.format(amount)
    }
}
