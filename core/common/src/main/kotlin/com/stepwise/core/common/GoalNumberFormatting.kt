package com.stepwise.core.common

import java.math.BigDecimal
import java.text.NumberFormat
import java.util.Locale

/** Preserve entered amounts. For computed rates retain at least two significant digits below one. */
fun formatGoalNumber(
    value: Double,
    locale: Locale,
    rate: Boolean = false,
): String {
    val formatter = NumberFormat.getNumberInstance(locale)
    if (!value.isFinite()) return formatter.format(value)
    val amount = BigDecimal.valueOf(value).stripTrailingZeros()
    formatter.maximumFractionDigits =
        if (rate) maxOf(2, amount.scale() - amount.precision() + 2) else maxOf(0, amount.scale())
    return formatter.format(amount)
}
