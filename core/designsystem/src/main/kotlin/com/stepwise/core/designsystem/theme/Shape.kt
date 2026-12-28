package com.stepwise.core.designsystem.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Shapes
import androidx.compose.ui.unit.dp

// Radii per DESIGN_HANDOFF.md §2 (owner-approved redesign): medium backs pills/segmented
// controls (14dp), large backs cards (20dp), extraLarge backs sheets (28-34dp, picked 32
// as the midpoint since Material3's Shapes has one slot per tier, not a range).
internal val StepwiseShapes =
    Shapes(
        extraSmall = RoundedCornerShape(4.dp),
        small = RoundedCornerShape(8.dp),
        medium = RoundedCornerShape(14.dp),
        large = RoundedCornerShape(20.dp),
        extraLarge = RoundedCornerShape(32.dp),
    )
