package com.stepwise.core.calculation

import com.stepwise.core.model.Metric
import com.stepwise.core.model.UnitSystem
import java.text.NumberFormat
import java.util.Locale

private const val KILOMETRES_PER_MILE = 1.609344
private const val KILOGRAMS_PER_POUND = 0.45359237
private const val CANONICAL_FRACTION_DIGITS = 340

data class FormattedMetricValue(
    val value: String,
    val unit: String,
)

/** Formats a read-only canonical measurement without changing its stored value. */
fun formatMetricValue(
    value: Double,
    metric: Metric,
    units: UnitSystem,
    locale: Locale,
): FormattedMetricValue {
    val conversion =
        when {
            metric.key == "distance_km" && metric.canonicalUnit == "km" -> KILOMETRES_PER_MILE to "mi"
            metric.key == "weight_kg" && metric.canonicalUnit == "kg" -> KILOGRAMS_PER_POUND to "lb"
            else -> return FormattedMetricValue(value.toString(), metric.canonicalUnit)
        }
    val imperial = units == UnitSystem.IMPERIAL
    val displayValue = if (imperial) value / conversion.first else value
    val formatter =
        NumberFormat.getNumberInstance(locale).apply {
            isGroupingUsed = false
            maximumFractionDigits = if (imperial) 2 else CANONICAL_FRACTION_DIGITS
        }
    return FormattedMetricValue(
        formatter.format(displayValue),
        if (imperial) conversion.second else metric.canonicalUnit,
    )
}
