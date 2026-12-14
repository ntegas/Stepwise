package com.stepwise.feature.onboardingauth

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.stepwise.core.designsystem.component.StepwiseButton
import com.stepwise.core.designsystem.component.StepwiseCard
import com.stepwise.core.designsystem.component.StepwiseOutlinedButton
import com.stepwise.core.designsystem.component.StepwiseTextField
import com.stepwise.core.designsystem.theme.StepwiseSpacing

@Composable
fun SignInRoute(viewModel: SignInViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    SignInScreen(
        state = state,
        onEmailChanged = viewModel::onEmailChanged,
        onPasswordChanged = viewModel::onPasswordChanged,
        onSignIn = viewModel::signIn,
        onSignUp = viewModel::signUp,
    )
}

@Composable
fun SignInScreen(
    state: SignInUiState,
    onEmailChanged: (String) -> Unit,
    onPasswordChanged: (String) -> Unit,
    onSignIn: () -> Unit,
    onSignUp: () -> Unit,
) {
    Column(
        modifier =
            Modifier
                .fillMaxSize()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(StepwiseSpacing.large),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        SignInBrand()
        StepwiseCard(modifier = Modifier.fillMaxWidth().padding(top = StepwiseSpacing.large)) {
            StepwiseTextField(
                value = state.email,
                onValueChange = onEmailChanged,
                label = stringResource(R.string.sign_in_email_label),
                keyboardType = KeyboardType.Email,
                modifier = Modifier.fillMaxWidth(),
            )
            StepwiseTextField(
                value = state.password,
                onValueChange = onPasswordChanged,
                label = stringResource(R.string.sign_in_password_label),
                keyboardType = KeyboardType.Password,
                visualTransformation = PasswordVisualTransformation(),
                modifier = Modifier.fillMaxWidth().padding(top = StepwiseSpacing.small),
            )
            SignInFeedback(state)
        }
        StepwiseButton(
            text = stringResource(R.string.sign_in_button),
            onClick = onSignIn,
            enabled = !state.isSubmitting,
            modifier = Modifier.fillMaxWidth().padding(top = StepwiseSpacing.large),
        )
        StepwiseOutlinedButton(
            text = stringResource(R.string.sign_up_button),
            onClick = onSignUp,
            enabled = !state.isSubmitting,
            modifier = Modifier.fillMaxWidth().padding(top = StepwiseSpacing.small),
        )
        Text(
            text = stringResource(R.string.sign_in_sync_caption),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = StepwiseSpacing.small),
        )
    }
}

@Composable
private fun SignInBrand() {
    val ink = MaterialTheme.colorScheme.onPrimary
    Column(Modifier.fillMaxWidth()) {
        Canvas(
            Modifier
                .background(MaterialTheme.colorScheme.primary, MaterialTheme.shapes.large)
                .padding(StepwiseSpacing.medium)
                .size(StepwiseSpacing.extraExtraLarge),
        ) {
            val unit = size.minDimension / ICON_VIEWPORT
            val steps =
                Path().apply {
                    moveTo(unit * LEFT, unit * BOTTOM)
                    lineTo(unit * FIRST, unit * BOTTOM)
                    lineTo(unit * FIRST, unit * SECOND)
                    lineTo(unit * SECOND, unit * SECOND)
                    lineTo(unit * SECOND, unit * FIRST)
                    lineTo(unit * RIGHT, unit * FIRST)
                    lineTo(unit * RIGHT, unit * TOP)
                    lineTo(unit * CORNER, unit * TOP)
                }
            drawPath(steps, ink, style = Stroke(unit * STROKE, cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
        Text(
            stringResource(R.string.sign_in_app_name),
            modifier = Modifier.padding(top = StepwiseSpacing.large),
            style = MaterialTheme.typography.headlineLarge,
        )
        Text(
            stringResource(R.string.sign_in_intro),
            modifier = Modifier.padding(top = StepwiseSpacing.small),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

// Coordinates in the Auth handoff's 24-unit staircase mark.
private const val ICON_VIEWPORT = 24f
private const val LEFT = 4f
private const val TOP = 5f
private const val FIRST = 9f
private const val SECOND = 14f
private const val CORNER = 16f
private const val BOTTOM = 19f
private const val RIGHT = 20f
private const val STROKE = 2.4f

@Composable
private fun SignInFeedback(state: SignInUiState) {
    if (state.error != null) {
        Text(
            text = stringResource(state.error.toStringRes()),
            color = MaterialTheme.colorScheme.error,
            modifier = Modifier.padding(top = StepwiseSpacing.small),
        )
    }
    if (state.signUpNeedsEmailConfirmation) {
        Text(
            text = stringResource(R.string.sign_up_confirm_email),
            modifier = Modifier.padding(top = StepwiseSpacing.small),
        )
    }
}

private fun SignInError.toStringRes(): Int =
    when (this) {
        SignInError.INVALID_CREDENTIALS -> R.string.sign_in_error_auth
        SignInError.NETWORK -> R.string.sign_in_error_network
        SignInError.UNKNOWN -> R.string.sign_in_error_generic
    }
