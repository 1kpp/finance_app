package com.example.budget.format

/**
 * Relative change from [previous] to [current], in whole percents (positive is growth).
 * Null when there is nothing to compare with.
 */
fun percentChange(current: Double, previous: Double): Long? {
    if (previous <= 0.0) return null
    return Math.round((current - previous) / previous * 100.0)
}

/** "▲ 8%", "▼ 3%" or "0%" for a [percentChange]; null when there is nothing to compare with. */
fun deltaText(percentChange: Long?): String? = when {
    percentChange == null -> null
    percentChange > 0 -> "▲ $percentChange%"
    percentChange < 0 -> "▼ ${-percentChange}%"
    else -> "0%"
}

/** Share of [amount] in [total] as "40%", or "<1%" when the slice is too small to round to a whole percent. */
fun shareText(amount: Double, total: Double): String {
    val percent = if (total > 0.0) amount / total * 100.0 else 0.0
    return if (percent > 0.0 && percent < 0.5) "<1%" else "${Math.round(percent)}%"
}
