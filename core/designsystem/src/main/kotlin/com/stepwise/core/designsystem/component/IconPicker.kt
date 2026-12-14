@file:OptIn(ExperimentalMaterial3Api::class)

package com.stepwise.core.designsystem.component

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import com.stepwise.core.designsystem.theme.StepwiseSpacing

/**
 * The colored rounded-square icon badge DESIGN_HANDOFF.md's Life Area/Goal mockups show on every
 * row (`docs/design/ui/LifeArea.dc.html`) - a plain outline square when [hasValue] is false
 * (nothing ever chosen) rather than hiding the badge, so the row's layout doesn't jump once one
 * is set. [backgroundColor] is the caller's to pick (e.g. indexing into
 * `StepwiseLifeAreaColors`), since this module has no concept of "which entity owns which
 * colour." [hasValue] defaults to "[icon] resolved" but callers pass it explicitly to distinguish
 * "never set anything" from "set a value this catalog no longer recognizes" (e.g. a value typed
 * into the old free-text icon field before this catalog existed) - both cases pass [icon] as
 * null, but only the first should look unset.
 */
@Composable
fun StepwiseIconBadge(
    icon: ImageVector?,
    backgroundColor: Color,
    modifier: Modifier = Modifier,
    contentDescription: String? = null,
    hasValue: Boolean = icon != null,
) {
    val background = if (hasValue) backgroundColor else MaterialTheme.colorScheme.surfaceVariant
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
 * Same shape as [StepwiseDatePickerField]/[StepwiseTimePickerField] (`DateTimePickerField.kt`'s
 * `PickerFieldRow`) - a [StepwiseTextField] plus a trailing affordance that opens an overlay,
 * rather than a one-off container, so this field stays drop-in next to sibling `StepwiseTextField`s
 * (same `isError`/`supportingText` capability) instead of looking like a different kind of field.
 * The trailing affordance is the picked [StepwiseIconBadge] itself rather than a generic icon,
 * since it is the more informative preview here. [iconLabel] is `@Composable` because it's the
 * caller's own localized lookup (`:core:designsystem` owns no string resources, per
 * `DESIGN_SYSTEM.md`'s "no component contains a string literal" rule) - called here only to
 * render the picked value's display text and content description, and again per cell inside the
 * grid sheet.
 */
@Composable
@Suppress("LongParameterList") // Same shape/reason as StepwiseDatePickerField (rule 25).
fun StepwiseIconPickerField(
    selectedKey: String,
    onSelectedKeyChange: (String) -> Unit,
    label: String,
    iconLabel: @Composable (String) -> String,
    modifier: Modifier = Modifier,
    isError: Boolean = false,
    supportingText: String? = null,
    badgeColor: Color = MaterialTheme.colorScheme.primary,
) {
    var sheetOpen by remember { mutableStateOf(false) }
    val selectedOption = StepwiseIconCatalog.firstOrNull { it.key == selectedKey }
    val displayText = selectedOption?.let { iconLabel(it.key) } ?: ""
    Row(verticalAlignment = Alignment.CenterVertically, modifier = modifier) {
        StepwiseTextField(
            value = displayText,
            onValueChange = {},
            label = label,
            isError = isError,
            supportingText = supportingText,
            readOnly = true,
            modifier = Modifier.weight(1f),
        )
        IconButton(onClick = { sheetOpen = true }) {
            StepwiseIconBadge(
                icon = selectedOption?.icon,
                backgroundColor = badgeColor,
                hasValue = selectedKey.isNotBlank(),
                contentDescription = displayText.ifBlank { null },
            )
        }
    }
    if (sheetOpen) {
        StepwiseIconPickerSheet(
            selectedKey = selectedKey,
            iconLabel = iconLabel,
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
    iconLabel: @Composable (String) -> String,
    onSelected: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    StepwiseBottomSheet(onDismiss = onDismiss) {
        LazyVerticalGrid(
            columns = GridCells.Fixed(ICON_COLUMNS),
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
                    Icon(imageVector = option.icon, contentDescription = iconLabel(option.key))
                }
            }
        }
    }
}

private const val ICON_COLUMNS = 5
