package com.stepwise.core.designsystem.component

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.stepwise.core.designsystem.theme.StepwiseSpacing

@Composable
fun StepwiseAssistChip(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    AssistChip(
        onClick = onClick,
        label = { Text(label, style = MaterialTheme.typography.labelLarge) },
        shape = CircleShape,
        border = null,
        colors =
            AssistChipDefaults.assistChipColors(
                containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                labelColor = MaterialTheme.colorScheme.primary,
            ),
        modifier = modifier,
    )
}

@Composable
fun StepwiseFilterChip(
    label: String,
    selected: Boolean,
    onSelectedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    FilterChip(
        selected = selected,
        enabled = enabled,
        shape = CircleShape,
        border = null,
        colors =
            FilterChipDefaults.filterChipColors(
                containerColor = MaterialTheme.colorScheme.surfaceVariant,
                labelColor = MaterialTheme.colorScheme.onSurface,
                selectedContainerColor = MaterialTheme.colorScheme.primary,
                selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
            ),
        onClick = { onSelectedChange(!selected) },
        label = { Text(label) },
        modifier = modifier,
    )
}

/**
 * A single-select row of [StepwiseFilterChip]s with an optional leading "none" chip — the exact
 * shape `:feature:goals`' own Life Area and Project pickers both duplicated byte-for-byte before
 * DEV-021 (`GoalFormScreen.kt`'s private `LifeAreaPicker`/`ProjectPicker`), and that DEV-021's
 * own Life Area picker (`:feature:vision`) would otherwise have duplicated a third time.
 *
 * Generic over [T] rather than taking a domain type directly: `:core:designsystem` depends on
 * nothing but Compose (this module's own `build.gradle.kts` comment, `ARCHITECTURE.md` §5) —
 * no `:core:model`, so this cannot take a `LifeArea`/`Project` parameter itself. Callers adapt
 * their own domain list via [itemId]/[itemLabel] instead.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun <T> StepwiseSingleSelectChipRow(
    items: List<T>,
    selectedId: String?,
    itemId: (T) -> String,
    itemLabel: (T) -> String,
    onSelectedChange: (String?) -> Unit,
    modifier: Modifier = Modifier,
    noneLabel: String? = null,
    wrap: Boolean = false,
) {
    val chip: @Composable (String?, String) -> Unit = { id, label ->
        StepwiseFilterChip(
            label = label,
            selected = selectedId == id,
            onSelectedChange = { onSelectedChange(if (selectedId == id) null else id) },
        )
    }
    val spacing = Arrangement.spacedBy(StepwiseSpacing.extraSmall)
    if (wrap) {
        FlowRow(modifier = modifier, horizontalArrangement = spacing) {
            if (noneLabel != null) chip(null, noneLabel)
            items.forEach { chip(itemId(it), itemLabel(it)) }
        }
    } else {
        LazyRow(modifier = modifier, horizontalArrangement = spacing) {
            if (noneLabel != null) item { chip(null, noneLabel) }
            items(items, key = itemId) { chip(itemId(it), itemLabel(it)) }
        }
    }
}
