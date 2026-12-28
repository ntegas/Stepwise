package com.stepwise.feature.quickadd

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.stepwise.core.designsystem.component.StepwiseBottomSheet
import com.stepwise.core.designsystem.component.StepwisePanel
import com.stepwise.core.designsystem.component.StepwiseRoundAction
import com.stepwise.core.designsystem.component.StepwiseSectionLabel
import com.stepwise.core.designsystem.component.StepwiseTile
import com.stepwise.core.designsystem.component.StepwiseTopBarAction
import com.stepwise.core.designsystem.theme.StepwiseDesign
import com.stepwise.core.designsystem.theme.StepwiseSpacing

/**
 * The global "+" entry point for actions and goals.
 *
 * The sheet opens directly and scrolls inside the available height on compact screens.
 *
 * Keep the two owner-approved choices. Phrase confirmation belongs to the Action form.
 */
@Composable
fun QuickAddSheet(
    onTypeSelected: (QuickAddType) -> Unit,
    onDismiss: () -> Unit,
    onPhrase: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    var phrase by rememberSaveable { mutableStateOf("") }
    StepwiseBottomSheet(onDismiss = onDismiss, expanded = true, modifier = modifier) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(StepwiseDesign.current.gap),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    stringResource(R.string.quickadd_title),
                    Modifier.weight(1f),
                    style = MaterialTheme.typography.headlineMedium,
                )
                StepwiseRoundAction(
                    StepwiseTopBarAction(Icons.Filled.Close, stringResource(R.string.quick_close), onDismiss),
                )
            }
            PhraseRow(phrase, { phrase = it }, { onPhrase(phrase.trim()) })
            StepwiseSectionLabel(stringResource(R.string.quick_manual))
            Row(horizontalArrangement = Arrangement.spacedBy(StepwiseSpacing.small)) {
                QuickAddType.entries.forEach { type ->
                    QuickAddTile(type, Modifier.weight(1f)) {
                        if (type == QuickAddType.TASK &&
                            phrase.isNotBlank()
                        ) {
                            onPhrase(phrase.trim())
                        } else {
                            onTypeSelected(type)
                        }
                    }
                }
            }
            Text(
                stringResource(R.string.quick_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun PhraseRow(
    value: String,
    onChange: (String) -> Unit,
    onContinue: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val hint = stringResource(R.string.quick_phrase)
    StepwisePanel {
        Row(
            Modifier.fillMaxWidth().padding(
                start = StepwiseDesign.current.gutter,
                end = 6.dp,
                top = 6.dp,
                bottom = 6.dp,
            ),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            BasicTextField(
                value = value,
                onValueChange = onChange,
                modifier = Modifier.weight(1f).semantics { contentDescription = hint },
                textStyle = MaterialTheme.typography.bodyLarge.copy(color = colors.onSurface),
                singleLine = true,
                cursorBrush = SolidColor(colors.primary),
            ) { field ->
                Box {
                    if (value.isEmpty()) {
                        Text(
                            hint,
                            color = colors.onSurfaceVariant,
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                    field()
                }
            }
            IconButton(
                onClick = onContinue,
                enabled = value.isNotBlank(),
                modifier = Modifier.background(colors.primary, CircleShape),
            ) {
                Icon(Icons.Filled.KeyboardArrowUp, stringResource(R.string.quick_continue), tint = colors.onPrimary)
            }
        }
    }
}

@Composable
private fun QuickAddTile(
    type: QuickAddType,
    modifier: Modifier,
    onClick: () -> Unit,
) {
    val accent =
        if (type ==
            QuickAddType.TASK
        ) {
            MaterialTheme.colorScheme.primary
        } else {
            StepwiseDesign.current.palette.goal
        }
    StepwisePanel(modifier) {
        Column(
            modifier = Modifier.fillMaxWidth().clickable(onClick = onClick).padding(StepwiseDesign.current.rowPadding),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(StepwiseSpacing.small),
        ) {
            StepwiseTile(type.icon(), accent)
            Text(stringResource(type.labelRes()), style = MaterialTheme.typography.titleMedium)
        }
    }
}

private fun QuickAddType.labelRes(): Int =
    when (this) {
        QuickAddType.TASK -> R.string.quickadd_type_task
        QuickAddType.GOAL -> R.string.quickadd_type_goal
    }

private fun QuickAddType.icon(): ImageVector =
    when (this) {
        QuickAddType.TASK -> Icons.Filled.CheckCircle
        QuickAddType.GOAL -> Icons.Filled.Star
    }
