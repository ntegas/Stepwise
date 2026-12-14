@file:OptIn(ExperimentalMaterial3Api::class)

package com.stepwise.feature.vision

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.stepwise.core.designsystem.component.StepwiseCard
import com.stepwise.core.designsystem.component.StepwiseErrorState
import com.stepwise.core.designsystem.component.StepwiseIconBadge
import com.stepwise.core.designsystem.component.StepwiseLargeTitleHeader
import com.stepwise.core.designsystem.component.StepwiseLoadingState
import com.stepwise.core.designsystem.component.StepwiseTopBarAction
import com.stepwise.core.designsystem.icon.stepwiseIconForKey
import com.stepwise.core.designsystem.theme.StepwiseLifeAreaColors
import com.stepwise.core.designsystem.theme.StepwiseSpacing
import com.stepwise.core.model.LifeArea
import com.stepwise.core.model.LifeAreaId

@Composable
fun LifeAreaListRoute(
    onLifeAreaClick: (LifeAreaId) -> Unit,
    onAddLifeAreaClick: () -> Unit,
    onBack: () -> Unit,
    viewModel: LifeAreaListViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    Scaffold(
        topBar = {
            StepwiseLargeTitleHeader(
                title = stringResource(R.string.life_area_list_title),
                leadingAction =
                    StepwiseTopBarAction(
                        icon = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = stringResource(R.string.life_area_form_back_content_description),
                        onClick = onBack,
                    ),
            )
        },
        floatingActionButton = {
            if (state !is LifeAreaListUiState.SignedOut) {
                FloatingActionButton(onClick = onAddLifeAreaClick) {
                    Icon(
                        imageVector = Icons.Filled.Add,
                        contentDescription = stringResource(R.string.life_area_list_add_content_description),
                    )
                }
            }
        },
    ) { padding ->
        LifeAreaListScreen(
            state = state,
            onLifeAreaClick = onLifeAreaClick,
            modifier = Modifier.padding(padding),
        )
    }
}

@Composable
fun LifeAreaListScreen(
    state: LifeAreaListUiState,
    onLifeAreaClick: (LifeAreaId) -> Unit,
    modifier: Modifier = Modifier,
) {
    when (state) {
        is LifeAreaListUiState.Loading -> {
            StepwiseLoadingState(modifier = modifier, label = stringResource(R.string.life_area_list_loading))
        }
        is LifeAreaListUiState.SignedOut -> Unit
        is LifeAreaListUiState.Error -> {
            StepwiseErrorState(modifier = modifier, message = stringResource(R.string.life_area_list_error_generic))
        }
        is LifeAreaListUiState.Content -> {
            LifeAreaListContent(modifier = modifier, state = state, onLifeAreaClick = onLifeAreaClick)
        }
    }
}

@Composable
private fun LifeAreaListContent(
    state: LifeAreaListUiState.Content,
    onLifeAreaClick: (LifeAreaId) -> Unit,
    modifier: Modifier = Modifier,
) {
    val activeHeader = stringResource(R.string.life_area_list_section_active)
    val archivedHeader = stringResource(R.string.life_area_list_section_archived)
    val isEmpty = state.active.isEmpty() && state.archived.isEmpty()
    LazyColumn(modifier = modifier.fillMaxSize().padding(StepwiseSpacing.medium)) {
        if (isEmpty) {
            item {
                Text(
                    text = stringResource(R.string.life_area_list_empty),
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        } else {
            lifeAreaSection(state.active, activeHeader, onLifeAreaClick)
            lifeAreaSection(state.archived, archivedHeader, onLifeAreaClick)
        }
    }
}

private fun LazyListScope.lifeAreaSection(
    lifeAreas: List<LifeArea>,
    header: String,
    onLifeAreaClick: (LifeAreaId) -> Unit,
) {
    if (lifeAreas.isEmpty()) return
    item {
        Text(
            text = header,
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.padding(bottom = StepwiseSpacing.small),
        )
    }
    itemsIndexed(lifeAreas, key = { _, area -> area.id.value }) { index, lifeArea ->
        LifeAreaRow(lifeArea = lifeArea, colorIndex = index, onClick = onLifeAreaClick)
    }
}

@Composable
private fun LifeAreaRow(
    lifeArea: LifeArea,
    colorIndex: Int,
    onClick: (LifeAreaId) -> Unit,
) {
    StepwiseCard(
        modifier =
            Modifier
                .fillMaxWidth()
                .padding(bottom = StepwiseSpacing.small)
                .clickable { onClick(lifeArea.id) },
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(StepwiseSpacing.small),
        ) {
            StepwiseIconBadge(
                icon = stepwiseIconForKey(lifeArea.icon),
                backgroundColor = StepwiseLifeAreaColors[colorIndex % StepwiseLifeAreaColors.size],
                hasValue = !lifeArea.icon.isNullOrBlank(),
            )
            Column {
                Text(text = lifeArea.name, style = MaterialTheme.typography.titleMedium)
                lifeArea.category?.takeIf { it.isNotBlank() }?.let { category ->
                    Text(text = category, style = MaterialTheme.typography.bodySmall)
                }
            }
        }
    }
}
