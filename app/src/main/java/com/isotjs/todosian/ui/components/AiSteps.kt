package com.isotjs.todosian.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.isotjs.todosian.R
import com.isotjs.todosian.data.ai.AiCleanup
import com.isotjs.todosian.data.ai.AiFailure
import com.isotjs.todosian.data.ai.AiStatus
import com.isotjs.todosian.data.ai.AiStepsResult
import com.isotjs.todosian.data.settings.AppSettings
import com.isotjs.todosian.data.settings.AppSettingsRepository
import kotlinx.coroutines.launch

/**
 * Asks Gemini Nano for steps, only on a tap, and offers them marked as AI. Hidden where AI is
 * switched off or no model on the device can come up with steps.
 */
@Composable
internal fun AiSteps(state: SubtaskPlanState, settings: AppSettings, appSettingsRepository: AppSettingsRepository) {
    LaunchedEffect(settings.aiCleanupEnabled, settings.aiModel) {
        AiCleanup.preferred = settings.preferredAiModel()
        if (settings.aiCleanupEnabled) AiCleanup.refresh()
    }
    val models by AiCleanup.models.collectAsStateWithLifecycle()
    val status = remember(models, settings.aiModel) { AiCleanup.stepsModel(models).second }
    val scope = rememberCoroutineScope()
    var running by remember { mutableStateOf(false) }
    var failure by remember { mutableStateOf<AiFailure?>(null) }
    var askSettings by remember { mutableStateOf(false) }
    var showSettings by remember { mutableStateOf(false) }
    if (!settings.aiCleanupEnabled || status == AiStatus.Unknown || status == AiStatus.Unavailable) return

    fun ask() {
        val title = state.parentTitle
        val offered = state.openAiSteps().orEmpty()
        failure = null
        running = true
        scope.launch {
            // Asked again: other ideas than those still on screen.
            val result = AiCleanup.suggestSteps(title, state.steps.map { it.words } + offered)
            running = false
            when (result) {
                is AiStepsResult.Suggested -> state.aiSteps = title to result.steps
                is AiStepsResult.Failed -> if (result.reason != AiFailure.LEFT_APP) failure = result.reason
            }
        }
    }

    val tertiary = MaterialTheme.colorScheme.tertiary
    val steps = state.openAiSteps()
    Column {
        if (!steps.isNullOrEmpty()) {
            SuggestedSteps(steps, state::addSteps) {
                Text(text = "✨ ${stringResource(R.string.ai_steps_source)}", style = MaterialTheme.typography.bodySmall, color = tertiary)
            }
        } else if (steps != null && state.aiSteps?.second.isNullOrEmpty()) {
            Text(
                text = stringResource(R.string.ai_steps_none),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        failure?.let {
            Text(
                text = stringResource(if (it == AiFailure.OTHER) R.string.ai_steps_failed else failureText(it)),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
            )
        }
        TextButton(
            onClick = { if (status == AiStatus.Available) ask() else askSettings = true },
            enabled = !running && state.parentTitle.isNotBlank(),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                BadgedSparkle(badge = "AI", filled = status == AiStatus.Available, tint = tertiary)
                Text(
                    text = stringResource(if (steps == null) R.string.ai_steps_button else R.string.ai_steps_again),
                    color = tertiary,
                    modifier = Modifier.padding(start = 8.dp),
                )
            }
        }
        if (running) LinearProgressIndicator(color = tertiary, modifier = Modifier.fillMaxWidth())
    }

    if (askSettings) {
        AiNotReadyDialog(
            message = stringResource(if (status == AiStatus.Downloadable) R.string.ai_steps_not_ready_downloadable else notReadyText(status)),
            onOpenSettings = {
                askSettings = false
                showSettings = true
            },
            onDismiss = { askSettings = false },
        )
    }
    if (showSettings) {
        AiSettingsDialog(settings = settings, appSettingsRepository = appSettingsRepository, onDismiss = { showSettings = false })
    }
}
