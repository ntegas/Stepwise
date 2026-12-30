package com.stepwise.app.design

import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role

/** Tells a screen reader both what the thing is and whether it is chosen. */
@Composable
internal fun Modifier.selectableCompat(
    on: Boolean,
    role: Role,
    source: MutableInteractionSource,
    onTap: () -> Unit,
): Modifier =
    if (role == Role.Checkbox || role == Role.Switch) {
        toggleable(on, source, LocalIndication.current, role = role) { onTap() }
    } else {
        selectable(on, source, LocalIndication.current, role = role, onClick = onTap)
    }
