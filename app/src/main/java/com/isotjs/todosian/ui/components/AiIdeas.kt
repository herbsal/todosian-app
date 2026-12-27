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
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.isotjs.todosian.R
import com.isotjs.todosian.data.ai.AiAnswer
import com.isotjs.todosian.data.ai.AiCleanup
import com.isotjs.todosian.data.ai.AiFailure
import com.isotjs.todosian.data.ai.AiStatus
import com.isotjs.todosian.data.settings.AppSettings
import com.isotjs.todosian.data.settings.AppSettingsRepository
import com.isotjs.todosian.utils.PassOn
import com.isotjs.todosian.utils.TagDefinitions
import com.isotjs.todosian.utils.TagDisplay
import com.isotjs.todosian.utils.TagDisplaySettings
import com.isotjs.todosian.utils.TaskText
import com.isotjs.todosian.utils.ai.AiTagsPrompt

/** Whether Gemini Nano can suggest something new here; null where AI is off or the device has no such model. */
@Composable
internal fun aiIdeasStatus(settings: AppSettings): AiStatus? {
    LaunchedEffect(settings.aiCleanupEnabled, settings.aiModel) {
        AiCleanup.preferred = settings.preferredAiModel()
        if (settings.aiCleanupEnabled) AiCleanup.refresh()
    }
    val models by AiCleanup.models.collectAsStateWithLifecycle()
    val status = remember(models, settings.aiModel) { AiCleanup.ideasModel(models).second }
    return status.takeIf { settings.aiCleanupEnabled && it != AiStatus.Unknown && it != AiStatus.Unavailable }
}

/** One question to the AI: whether it is being answered, and why it failed. */
@Stable
internal class AiQuestion {
    var running by mutableStateOf(false)
        private set
    var failure by mutableStateOf<AiFailure?>(null)
        private set

    /** Runs [question] and gives its answer, or null after noting why there is none. */
    suspend fun <T> ask(question: suspend () -> AiAnswer<T>): T? {
        failure = null
        running = true
        try {
            return when (val answer = question()) {
                is AiAnswer.Suggested -> answer.value
                is AiAnswer.Failed -> {
                    if (answer.reason != AiFailure.LEFT_APP) failure = answer.reason
                    null
                }
            }
        } finally {
            running = false
        }
    }
}

/**
 * A button that asks the AI, with a bar while it works and the reason when it fails. Without a
 * model it says what is missing and leads to the AI settings.
 */
@Composable
internal fun AiAskButton(
    label: String,
    failedText: String,
    status: AiStatus,
    question: AiQuestion,
    enabled: Boolean,
    settings: AppSettings,
    appSettingsRepository: AppSettingsRepository,
    onAsk: () -> Unit,
) {
    var askSettings by remember { mutableStateOf(false) }
    var showSettings by remember { mutableStateOf(false) }
    val tertiary = MaterialTheme.colorScheme.tertiary
    question.failure?.let {
        Text(
            text = if (it == AiFailure.OTHER) failedText else stringResource(failureText(it)),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.error,
        )
    }
    TextButton(
        onClick = { if (status == AiStatus.Available) onAsk() else askSettings = true },
        enabled = enabled && !question.running,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            BadgedSparkle(badge = "AI", filled = status == AiStatus.Available, tint = tertiary)
            Text(text = label, color = tertiary, modifier = Modifier.padding(start = 8.dp))
        }
    }
    if (question.running) LinearProgressIndicator(color = tertiary, modifier = Modifier.fillMaxWidth())

    if (askSettings) {
        AiNotReadyDialog(
            message = stringResource(if (status == AiStatus.Downloadable) R.string.ai_ideas_not_ready_downloadable else notReadyText(status)),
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

/** The tags the AI picked for one task's text field; one per field. */
@Stable
internal class AiTagIdeasState {
    val question = AiQuestion()

    /** The words asked about with the tags for them; other words make them outdated. */
    var ideas by mutableStateOf<Pair<String, List<PassOn>>?>(null)
        private set

    /** Asks for tags of the tag note for the task [text], where a model for it is on the device. */
    suspend fun ask(text: String, definitions: TagDefinitions) {
        if (question.running || definitions.isEmpty || AiCleanup.ideasModel().second != AiStatus.Available) return
        val title = titleOf(text, definitions)
        if (title.isBlank()) return
        question.ask { AiCleanup.suggestTags(listOf(text), definitions) }?.let { ideas = title to it.first() }
    }

    /** The tags that still fit the task [text]. */
    fun open(text: String, definitions: TagDefinitions): List<PassOn> {
        val (title, tags) = ideas ?: return emptyList()
        return if (title == titleOf(text, definitions)) tags.filter { AiTagsPrompt.fits(text, it, definitions) } else emptyList()
    }

    private fun titleOf(text: String, definitions: TagDefinitions) = TagDisplay.split(text, definitions, TagDisplaySettings()).title
}

/** Tags the AI suggests for the task [text] after a tap on its button; a tap takes one or all. */
@Composable
internal fun AiTagIdeas(state: AiTagIdeasState, text: String, definitions: TagDefinitions, onTake: (String) -> Unit) {
    val open = state.open(text, definitions)
    Column {
        state.question.failure?.let {
            Text(
                text = if (it == AiFailure.OTHER) stringResource(R.string.ai_tags_failed) else stringResource(failureText(it)),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
            )
        }
        if (state.question.running) {
            LinearProgressIndicator(color = MaterialTheme.colorScheme.tertiary, modifier = Modifier.fillMaxWidth().padding(top = 4.dp))
        }
        if (open.isNotEmpty()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "✨ ${stringResource(R.string.ai_tags_source)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.tertiary,
                    modifier = Modifier.weight(1f),
                )
                if (open.size > 1) {
                    TextButton(onClick = { onTake(open.fold(text, TaskText::withTag)) }) {
                        Text(text = stringResource(R.string.ai_ideas_take_all))
                    }
                }
            }
            TagChips(open) { onTake(TaskText.withTag(text, it)) }
        }
    }
}
