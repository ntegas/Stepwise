@file:OptIn(ExperimentalMaterial3Api::class)

package com.stepwise.feature.vision

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.stepwise.core.designsystem.component.StepwiseButton
import com.stepwise.core.designsystem.component.StepwiseCard
import com.stepwise.core.designsystem.component.StepwiseLargeTitleHeader
import com.stepwise.core.designsystem.component.StepwiseLoadingState
import com.stepwise.core.designsystem.component.StepwiseTextField
import com.stepwise.core.designsystem.component.StepwiseTopBarAction
import com.stepwise.core.designsystem.theme.StepwiseSpacing

@Composable
fun VisionFormRoute(
    onSaved: () -> Unit,
    onBack: () -> Unit,
    viewModel: VisionFormViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LaunchedEffect(state.saved) {
        if (state.saved) onSaved()
    }
    VisionFormScreen(
        state = state,
        onBack = onBack,
        onContentChanged = viewModel::onContentChanged,
        onSave = viewModel::save,
    )
}

@Composable
fun VisionFormScreen(
    state: VisionFormUiState,
    onBack: () -> Unit,
    onContentChanged: (String) -> Unit,
    onSave: () -> Unit,
) {
    val title =
        state.lifeAreaName?.let { stringResource(R.string.vision_form_title_area, it) }
            ?: stringResource(R.string.vision_form_title_whole_life)
    Scaffold(
        topBar = {
            StepwiseLargeTitleHeader(
                title = title,
                leadingAction =
                    StepwiseTopBarAction(
                        icon = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = stringResource(R.string.vision_form_back_content_description),
                        onClick = onBack,
                    ),
            )
        },
    ) { padding ->
        if (state.isLoading) {
            StepwiseLoadingState(modifier = Modifier.padding(padding))
        } else {
            Column(
                modifier =
                    Modifier
                        .fillMaxSize()
                        .padding(padding)
                        .imePadding()
                        .verticalScroll(rememberScrollState())
                        .padding(StepwiseSpacing.medium),
            ) {
                VisionEditor(state, onContentChanged)
                if (state.hasError) {
                    Text(
                        text = stringResource(R.string.vision_form_error_generic),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.padding(top = StepwiseSpacing.small),
                    )
                }
                StepwiseButton(
                    text = stringResource(R.string.vision_form_save),
                    onClick = onSave,
                    enabled = !state.isSubmitting,
                    modifier = Modifier.fillMaxWidth().padding(top = StepwiseSpacing.medium),
                )
            }
        }
    }
}

@Composable
private fun VisionEditor(
    state: VisionFormUiState,
    onContentChanged: (String) -> Unit,
) {
    Text(
        text = stringResource(R.string.vision_form_optional),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(bottom = StepwiseSpacing.large),
    )
    val prompt = if (state.lifeAreaId == null) R.string.vision_form_prompt else R.string.vision_form_prompt_area
    Text(
        text = stringResource(prompt),
        style = MaterialTheme.typography.titleMedium,
        modifier = Modifier.padding(bottom = StepwiseSpacing.small),
    )
    StepwiseCard(modifier = Modifier.fillMaxWidth()) {
        StepwiseTextField(
            value = state.content,
            onValueChange = onContentChanged,
            label = stringResource(R.string.vision_form_content_label),
            singleLine = false,
            modifier = Modifier.fillMaxWidth().heightIn(min = StepwiseSpacing.extraExtraLarge * EDITOR_ROWS),
        )
    }
}

private const val EDITOR_ROWS = 3
