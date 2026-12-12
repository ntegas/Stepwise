package com.stepwise.feature.activities

import androidx.compose.runtime.compositionLocalOf
import com.stepwise.core.model.UnitSystem

val LocalMeasurementUnits = compositionLocalOf { UnitSystem.METRIC }
