package com.stepwise.feature.vision

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.stepwise.core.designsystem.component.StepwiseDivider
import com.stepwise.core.designsystem.component.StepwiseEditHeader
import com.stepwise.core.designsystem.component.StepwiseLoadingState
import com.stepwise.core.designsystem.component.StepwisePanel
import com.stepwise.core.designsystem.component.StepwiseSectionLabel
import com.stepwise.core.designsystem.theme.StepwiseDesign
import com.stepwise.core.designsystem.theme.StepwiseSpacing
import com.stepwise.core.model.LifeAreaId
import com.stepwise.domain.usecase.LifeAreaOverview

@Composable
fun VisionFormRoute(
    onSaved: () -> Unit,
    onBack: () -> Unit,
    onEditAreaVision: ((LifeAreaId) -> Unit)? = null,
    viewModel: VisionFormViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LaunchedEffect(state.saved) {
        if (state.saved) onSaved()
    }
    val areas =
        if (onEditAreaVision != null) {
            val plan: LifePlanOverviewViewModel = hiltViewModel()
            val overview by plan.state.collectAsStateWithLifecycle()
            (overview as? LifePlanOverviewUiState.Content)?.overview?.areas.orEmpty()
        } else {
            emptyList()
        }
    VisionFormScreen(
        areas = areas,
        onEditAreaVision = onEditAreaVision,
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
    areas: List<LifeAreaOverview> = emptyList(),
    onEditAreaVision: ((LifeAreaId) -> Unit)? = null,
) {
    val title =
        state.lifeAreaName?.let { stringResource(R.string.vision_form_title_area, it) }
            ?: stringResource(R.string.vision_form_title_whole_life)
    Scaffold(
        topBar = {
            StepwiseEditHeader(
                title = title,
                onClose = onBack,
                closeLabel = stringResource(R.string.vision_close),
                closeDescription = stringResource(R.string.vision_form_back_content_description),
                saveLabel = stringResource(R.string.vision_form_save),
                onSave = onSave,
                enabled = !state.isLoading && !state.isSubmitting,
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
                        .padding(horizontal = StepwiseDesign.current.gutter),
                verticalArrangement = Arrangement.spacedBy(StepwiseDesign.current.gap),
            ) {
                VisionEditor(state, onContentChanged)
                if (state.hasError) {
                    Text(
                        text = stringResource(R.string.vision_form_error_generic),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
                if (areas.isNotEmpty() && onEditAreaVision != null) {
                    AreaVisions(areas, onEditAreaVision)
                }
                Spacer(Modifier.size(StepwiseSpacing.medium))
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
    )
    val prompt = if (state.lifeAreaId == null) R.string.vision_form_prompt else R.string.vision_form_prompt_area
    StepwiseSectionLabel(stringResource(prompt), Modifier.padding(top = StepwiseSpacing.small))
    val label = stringResource(R.string.vision_form_content_label)
    StepwisePanel {
        BasicTextField(
            value = state.content,
            onValueChange = onContentChanged,
            textStyle = MaterialTheme.typography.titleMedium.copy(color = MaterialTheme.colorScheme.onSurface),
            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
            modifier = Modifier.fillMaxWidth().semantics { contentDescription = label },
            decorationBox = { field ->
                Box(
                    Modifier
                        .fillMaxWidth()
                        .padding(StepwiseSpacing.medium)
                        .heightIn(min = StepwiseSpacing.extraExtraLarge * EDITOR_ROWS),
                ) {
                    if (state.content.isEmpty()) {
                        Text(
                            label,
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    field()
                }
            },
        )
    }
}

@Composable
private fun AreaVisions(
    areas: List<LifeAreaOverview>,
    onEdit: (LifeAreaId) -> Unit,
) {
    StepwiseSectionLabel(stringResource(R.string.vision_by_area), Modifier.padding(top = StepwiseSpacing.medium))
    StepwisePanel {
        areas.forEachIndexed { index, area ->
            if (index > 0) StepwiseDivider()
            Row(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .clickable { onEdit(area.lifeArea.id) }
                        .padding(
                            horizontal = StepwiseDesign.current.gutter,
                            vertical = StepwiseDesign.current.rowPadding,
                        ),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(StepwiseDesign.current.gap),
            ) {
                Spacer(Modifier.size(StepwiseDesign.current.gap).background(areaColor(index), CircleShape))
                Column(Modifier.weight(1f)) {
                    StepwiseSectionLabel(area.lifeArea.name)
                    Text(
                        area.vision?.content?.takeIf { it.isNotBlank() } ?: stringResource(R.string.vision_area_blank),
                        style = MaterialTheme.typography.bodyLarge,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Icon(
                    Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

private const val EDITOR_ROWS = 3
