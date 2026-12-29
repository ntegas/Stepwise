package com.stepwise.core.calculation

import com.stepwise.core.model.Metric
import com.stepwise.core.model.MetricId
import com.stepwise.core.model.UnitSystem
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import java.util.Locale

class MetricValueFormattingTest {
    @Test
    fun `distance and weight use the selected unit and locale`() {
        val distance = Metric(MetricId("distance"), "distance_km", "km")
        val weight = Metric(MetricId("weight"), "weight_kg", "kg")

        assertEquals(
            FormattedMetricValue("6.21", "mi"),
            formatMetricValue(10.0, distance, UnitSystem.IMPERIAL, Locale.US),
        )
        assertEquals(
            FormattedMetricValue("22,05", "lb"),
            formatMetricValue(10.0, weight, UnitSystem.IMPERIAL, Locale.GERMANY),
        )
        assertEquals(FormattedMetricValue("10", "km"), formatMetricValue(10.0, distance, UnitSystem.METRIC, Locale.US))
    }

    @Test
    fun `money and custom metrics retain their original representation`() {
        val money = Metric(MetricId("money"), "amount_minor_units", "minor_units")
        val custom = Metric(MetricId("custom"), "custom_distance", "km")

        assertEquals(
            FormattedMetricValue("100.0", "minor_units"),
            formatMetricValue(100.0, money, UnitSystem.IMPERIAL, Locale.US),
        )
        assertEquals(
            FormattedMetricValue("10.0", "km"),
            formatMetricValue(10.0, custom, UnitSystem.IMPERIAL, Locale.US),
        )
    }
}
