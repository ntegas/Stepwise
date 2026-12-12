@file:OptIn(ExperimentalMaterial3Api::class)

package com.stepwise.app.programme

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.stepwise.app.R
import com.stepwise.core.designsystem.component.StepwiseCard
import com.stepwise.core.designsystem.component.StepwiseTopBar
import com.stepwise.core.designsystem.component.StepwiseTopBarAction
import com.stepwise.core.designsystem.theme.StepwiseSpacing

/**
 * FB-W07 user-flow review (CRITICAL) fix: the "My Programmes" management list, reached from the
 * Goals hub tab's own "Manage" row (`feature/goals/GoalsListScreen.kt`) the same way
 * Activities/Habits/Projects already are - Quick Add's own "Programme" option still goes straight
 * to create (unchanged), this is the way back to an *existing* one.
 */
@Composable
internal fun ProgrammeListRoute(
    onBack: () -> Unit,
    onCreate: () -> Unit,
    onEdit: (String) -> Unit,
    onHistory: (String) -> Unit,
    viewModel: ProgrammeListViewModel = hiltViewModel(),
) {
    LaunchedEffect(Unit) { viewModel.refresh() }
    val state by viewModel.state.collectAsStateWithLifecycle()
    Scaffold(
        topBar = { ProgrammeListTopBar(onBack = onBack) },
        floatingActionButton = {
            if (!state.signedOut) {
                FloatingActionButton(onClick = onCreate) {
                    Icon(Icons.Filled.Add, contentDescription = stringResource(R.string.programme_add))
                }
            }
        },
    ) { padding ->
        when {
            state.failed -> Text(stringResource(R.string.programme_list_error), modifier = Modifier.padding(padding))
            state.programmes.isEmpty() && !state.loading ->
                Text(stringResource(R.string.programme_list_empty), modifier = Modifier.padding(padding))
            else ->
                LazyColumn(
                    modifier = Modifier.fillMaxSize().padding(padding).padding(StepwiseSpacing.medium),
                    verticalArrangement = Arrangement.spacedBy(StepwiseSpacing.small),
                ) {
                    items(state.programmes, key = { it.id }) { programme ->
                        StepwiseCard(modifier = Modifier.fillMaxWidth().clickable { onEdit(programme.id) }) {
                            Column {
                                Text(programme.title)
                                TextButton(onClick = { onHistory(programme.id) }) {
                                    Text(stringResource(R.string.composition_history_title))
                                }
                            }
                        }
                    }
                }
        }
    }
}

@Composable
private fun ProgrammeListTopBar(onBack: () -> Unit) {
    StepwiseTopBar(
        title = stringResource(R.string.programme_list_title),
        navigationAction =
            StepwiseTopBarAction(
                icon = Icons.AutoMirrored.Filled.ArrowBack,
                contentDescription = stringResource(R.string.programme_back),
                onClick = onBack,
            ),
    )
}
