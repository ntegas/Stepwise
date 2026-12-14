@file:OptIn(ExperimentalMaterial3Api::class)

package com.stepwise.core.designsystem.component

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import com.stepwise.core.designsystem.icon.StepwiseIconCatalog
import com.stepwise.core.designsystem.icon.stepwiseIconForKey
import com.stepwise.core.designsystem.theme.StepwiseSpacing

/**
 * The colored rounded-square icon badge DESIGN_HANDOFF.md's Life Area/Goal mockups show on every
 * row (`docs/design/ui/LifeArea.dc.html`) - a plain outline square when [icon] is null (nothing
 * selected yet) rather than hiding the badge, so the row's layout doesn't jump once one is set.
 * [backgroundColor] is the caller's to pick (e.g. indexing into `StepwiseLifeAreaColors`), since
 * this module has no concept of "which entity owns which colour."
 */
@Composable
fun StepwiseIconBadge(
    icon: ImageVector?,
    backgroundColor: Color,
    modifier: Modifier = Modifier,
    contentDescription: String? = null,
) {
    val background = if (icon != null) backgroundColor else MaterialTheme.colorScheme.surfaceVariant
    Box(
        modifier =
            modifier
                .size(40.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(background),
        contentAlignment = Alignment.Center,
    ) {
        if (icon != null) {
            Icon(imageVector = icon, contentDescription = contentDescription, tint = Color.White)
        }
    }
}

/**
 * A tappable field that opens a grid of ready-made icons instead of a keyboard - replaces the
 * plain `StepwiseTextField` Life Area's icon field used before this component existed, which
 * asked the user to type an icon with no gallery backing it at all.
 */
@Composable
fun StepwiseIconPickerField(
    selectedKey: String,
    onSelectedKeyChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    badgeColor: Color = MaterialTheme.colorScheme.primary,
) {
    var sheetOpen by remember { mutableStateOf(false) }
    OutlinedCard(
        modifier = modifier.fillMaxWidth().clickable { sheetOpen = true },
    ) {
        Row(
            modifier = Modifier.padding(StepwiseSpacing.medium),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(StepwiseSpacing.small),
        ) {
            StepwiseIconBadge(icon = stepwiseIconForKey(selectedKey), backgroundColor = badgeColor)
            Text(text = label, style = MaterialTheme.typography.bodyLarge)
        }
    }
    if (sheetOpen) {
        StepwiseIconPickerSheet(
            selectedKey = selectedKey,
            onSelected = {
                onSelectedKeyChange(it)
                sheetOpen = false
            },
            onDismiss = { sheetOpen = false },
        )
    }
}

@Composable
private fun StepwiseIconPickerSheet(
    selectedKey: String,
    onSelected: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    StepwiseBottomSheet(onDismiss = onDismiss) {
        LazyVerticalGrid(
            columns = GridCells.Fixed(5),
            horizontalArrangement = Arrangement.spacedBy(StepwiseSpacing.small),
            verticalArrangement = Arrangement.spacedBy(StepwiseSpacing.small),
            modifier = Modifier.heightIn(max = 320.dp),
        ) {
            items(StepwiseIconCatalog, key = { it.key }) { option ->
                val selected = option.key == selectedKey
                val background =
                    if (selected) {
                        MaterialTheme.colorScheme.primaryContainer
                    } else {
                        MaterialTheme.colorScheme.surfaceVariant
                    }
                Box(
                    modifier =
                        Modifier
                            .size(56.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(background)
                            .clickable { onSelected(option.key) },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(imageVector = option.icon, contentDescription = option.key)
                }
            }
        }
    }
}
