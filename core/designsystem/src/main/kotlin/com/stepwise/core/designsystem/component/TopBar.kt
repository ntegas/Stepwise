package com.stepwise.core.designsystem.component

import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.TopAppBarScrollBehavior
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow

/**
 * The one top bar every screen uses (DEVELOPMENT_PROTOCOL.md rule 20) — a
 * screen never assembles its own `TopAppBar` with ad hoc styling.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StepwiseTopBar(
    title: String,
    modifier: Modifier = Modifier,
    navigationAction: StepwiseTopBarAction? = null,
    action: StepwiseTopBarAction? = null,
    scrollBehavior: TopAppBarScrollBehavior? = null,
    secondaryAction: StepwiseTopBarAction? = null,
) {
    CenterAlignedTopAppBar(
        title = {
            Text(
                title,
                style = MaterialTheme.typography.titleLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        },
        colors =
            TopAppBarDefaults.topAppBarColors(
                containerColor = MaterialTheme.colorScheme.background,
                navigationIconContentColor = MaterialTheme.colorScheme.primary,
                actionIconContentColor = MaterialTheme.colorScheme.primary,
            ),
        modifier = modifier,
        navigationIcon = {
            navigationAction?.let { nav ->
                IconButton(onClick = nav.onClick) {
                    Icon(imageVector = nav.icon, contentDescription = nav.contentDescription)
                }
            }
        },
        actions = {
            listOfNotNull(action, secondaryAction).forEach { act ->
                IconButton(onClick = act.onClick) {
                    Icon(imageVector = act.icon, contentDescription = act.contentDescription)
                }
            }
        },
        scrollBehavior = scrollBehavior,
    )
}
