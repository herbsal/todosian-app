package com.isotjs.todosian.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.isotjs.todosian.R
import com.isotjs.todosian.data.ai.AiCleanup
import com.isotjs.todosian.data.ai.AiCleanupResult
import com.isotjs.todosian.data.ai.AiFailure
import com.isotjs.todosian.data.ai.AiStatus
import com.isotjs.todosian.data.settings.AppSettings
import com.isotjs.todosian.data.settings.AppSettingsRepository
import com.isotjs.todosian.utils.TaskMarkers
import com.isotjs.todosian.utils.ai.AiTextGuard
import com.isotjs.todosian.utils.ai.AiTextHistory
import kotlinx.coroutines.launch

/**
 * ✨ with a small sign in its upper corner. Two of them sit side by side at a task's text field:
 * "#" switches tag recognition, "AI" cleans the text up with Gemini Nano.
 */
@Composable
fun BadgedSparkle(badge: String, filled: Boolean, tint: Color, badgeColor: Color = tint) {
    // One star with the badge ("AI", "#") in place of the small star top right.
    Box(modifier = Modifier.size(26.dp)) {
        Icon(
            imageVector = if (filled) SingleSparkleFilled else SingleSparkleOutlined,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(20.dp).align(Alignment.BottomStart),
        )
        Text(
            text = badge,
            color = badgeColor,
            fontSize = 10.sp,
            lineHeight = 10.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.align(Alignment.TopEnd),
        )
    }
}

/** What the AI cleanup of one text field is doing; one per field. [T] is what "Undo" brings back. */
@Stable
class AiCleanupState<T : Any> {
    var running by mutableStateOf(false)
        internal set

    /** The texts before the cleanups, for "Undo" as long as the task is open. */
    var history by mutableStateOf(AiTextHistory<T>())
        internal set
    var failure by mutableStateOf<AiFailure?>(null)
        internal set
    var unchanged by mutableStateOf(false)
        internal set

    /** Why the AI's answer was not taken, and the answer itself. */
    var rejection by mutableStateOf<AiTextGuard.Rejection?>(null)
        internal set
    var rejectedAnswer by mutableStateOf<String?>(null)
        internal set

    /** The text a failure or "nothing to clean up" belongs to; typing on hides the note. */
    internal var noticeText by mutableStateOf<String?>(null)

    /** A suggestion was taken over what was there [before]. */
    internal fun taken(before: T) {
        history = history.cleaned(before)
    }

    internal fun clearNotice() {
        failure = null
        rejection = null
        rejectedAnswer = null
        unchanged = false
        noticeText = null
    }
}

@Composable
fun <T : Any> rememberAiCleanupState(): AiCleanupState<T> = remember { AiCleanupState<T>() }

/** The button is shown when the setting is on and the device has (or can load) Gemini Nano. */
@Composable
fun aiCleanupShown(settings: AppSettings): Boolean {
    val status by AiCleanup.status.collectAsStateWithLifecycle()
    LaunchedEffect(settings.aiCleanupEnabled, settings.aiModel) {
        AiCleanup.preferred = settings.preferredAiModel()
        if (settings.aiCleanupEnabled) AiCleanup.refresh()
    }
    return settings.aiCleanupEnabled && status != AiStatus.Unknown && status != AiStatus.Unavailable
}

/**
 * The "AI" button at the end of a task's text field. Tapping it cleans up [currentText] and hands
 * the result to [onCleaned]; nothing is loaded or sent anywhere without the person's yes.
 * [snapshot] is what "Undo" goes back to, also with date and tags shown beside the field.
 * [prepare] runs right before, e.g. to turn tag words into tags so the AI does not get them.
 * [protect] gives the parts of the text the AI must keep, e.g. words that become a tag.
 * [verify] may reject a result (e.g. when the words for a date changed).
 * [onAnswered] runs once the AI is done, with the new text or null when it stayed as it was.
 */
@Composable
fun <T : Any> AiCleanupButton(
    state: AiCleanupState<T>,
    settings: AppSettings,
    appSettingsRepository: AppSettingsRepository,
    currentText: () -> String,
    snapshot: () -> T,
    onCleaned: (String) -> Unit,
    markers: TaskMarkers = TaskMarkers.Default,
    prepare: () -> Unit = {},
    protect: (text: String) -> List<IntRange> = { emptyList() },
    verify: (original: String, cleaned: String) -> Boolean = { _, _ -> true },
    onAnswered: suspend (cleaned: String?) -> Unit = {},
) {
    val status by AiCleanup.status.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    var askSettings by remember { mutableStateOf(false) }
    var showSettings by remember { mutableStateOf(false) }
    var askHint by remember { mutableStateOf(false) }

    fun run() {
        if (state.running) return
        val before = snapshot()
        prepare()
        val start = currentText()
        if (start.isBlank()) return
        state.clearNotice()
        state.running = true
        scope.launch {
            val result = AiCleanup.clean(start, markers, protect(start)) { cleaned -> verify(start, cleaned) }
            state.running = false
            // Typed on while the AI worked: the newer words win, the result is dropped.
            if (currentText() != start) return@launch
            state.noticeText = start
            when (result) {
                is AiCleanupResult.Cleaned -> {
                    state.history = state.history.cleaned(before)
                    onCleaned(result.text)
                    onAnswered(result.text)
                }
                AiCleanupResult.Unchanged -> {
                    state.unchanged = true
                    onAnswered(null)
                }
                is AiCleanupResult.Failed -> if (result.reason != AiFailure.LEFT_APP) {
                    state.failure = result.reason
                    state.rejection = result.rejection
                    state.rejectedAnswer = result.answer
                    if (result.reason == AiFailure.UNSAFE) onAnswered(null)
                }
            }
        }
    }

    fun tap() {
        when (status) {
            AiStatus.Available -> if (!settings.aiCleanupHintShown) askHint = true else run()
            // Not ready yet: offer the AI settings, where the person sees what is missing and can load it.
            else -> askSettings = true
        }
    }

    val description = stringResource(R.string.ai_cleanup_button)
    val hasText = currentText().isNotBlank()
    EdgeIconButton(
        onClick = ::tap,
        selected = false,
        enabled = hasText && !state.running,
        description = description,
    ) {
        if (state.running || status is AiStatus.Downloading) {
            CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.tertiary)
        } else {
            BadgedSparkle(
                badge = "AI",
                filled = status == AiStatus.Available,
                tint = MaterialTheme.colorScheme.tertiary.copy(alpha = edgeIconAlpha(hasText)),
            )
        }
    }

    if (askSettings) {
        AiNotReadyDialog(
            message = stringResource(notReadyText(status)),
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

    if (askHint) {
        AlertDialog(
            onDismissRequest = { askHint = false },
            icon = { BadgedSparkle(badge = "AI", filled = true, tint = MaterialTheme.colorScheme.tertiary) },
            title = { Text(text = stringResource(R.string.ai_cleanup_hint_title)) },
            text = { Text(text = stringResource(R.string.ai_cleanup_hint_message)) },
            confirmButton = {
                TextButton(onClick = {
                    askHint = false
                    appSettingsRepository.setAiCleanupHintShown()
                    run()
                }) { Text(text = stringResource(R.string.ai_cleanup_hint_confirm)) }
            },
        )
    }
}

/** Says why the AI can't work yet and leads to its settings, where a model can be loaded. */
@Composable
internal fun AiNotReadyDialog(message: String, onOpenSettings: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { BadgedSparkle(badge = "AI", filled = false, tint = MaterialTheme.colorScheme.tertiary) },
        title = { Text(text = stringResource(R.string.ai_cleanup_not_ready_title)) },
        text = { Text(text = message) },
        confirmButton = {
            TextButton(onClick = onOpenSettings) { Text(text = stringResource(R.string.ai_cleanup_open_settings)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(text = stringResource(R.string.ai_cleanup_download_cancel)) }
        },
    )
}

internal fun notReadyText(status: AiStatus): Int = when (status) {
    AiStatus.Downloadable -> R.string.ai_cleanup_not_ready_downloadable
    is AiStatus.Downloading -> R.string.ai_cleanup_not_ready_downloading
    AiStatus.Preparing -> R.string.ai_cleanup_not_ready_preparing
    else -> R.string.ai_cleanup_not_ready_other
}

/**
 * Under the text field: a thin bar while the AI works, then why it did not work, or
 * "✨ Cleaned up with AI · Undo". Undo stays while the task is open, also after more typing, and
 * brings back everything ([snapshot]) from before the cleanup; "Redo" returns to the newer one.
 */
@Composable
fun <T : Any> AiCleanupNotice(state: AiCleanupState<T>, currentText: String, snapshot: T, onRestore: (T) -> Unit) {
    if (state.running) {
        LinearProgressIndicator(
            color = MaterialTheme.colorScheme.tertiary,
            modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
        )
        return
    }
    val noticeShown = state.noticeText == currentText
    val failure = state.failure.takeIf { noticeShown }
    if (failure != null) {
        Column(modifier = Modifier.padding(top = 4.dp)) {
            val rejection = state.rejection
            Text(
                text = if (rejection == null) {
                    stringResource(failureText(failure))
                } else {
                    stringResource(R.string.ai_cleanup_failed_unsafe_reason, stringResource(rejectionText(rejection)))
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
            )
            state.rejectedAnswer?.takeIf { it.isNotBlank() }?.let { answer ->
                Text(
                    text = stringResource(R.string.ai_cleanup_rejected_answer, answer),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    } else if (noticeShown && state.unchanged) {
        Text(
            text = stringResource(R.string.ai_cleanup_unchanged),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 4.dp),
        )
    }

    fun restore(step: Pair<T, AiTextHistory<T>>?) {
        val (earlier, after) = step ?: return
        state.clearNotice()
        state.history = after
        onRestore(earlier)
    }
    val history = state.history
    AiHistoryRow(
        history = history,
        doneText = R.string.ai_cleanup_done,
        undoneText = R.string.ai_cleanup_undone,
        onUndo = { restore(history.undo(snapshot)) },
        onRedo = { restore(history.redo(snapshot)) },
    )
}

/** "✨ [doneText] · Undo" once something of the AI was taken; after going back also "Redo". */
@Composable
internal fun AiHistoryRow(history: AiTextHistory<*>, doneText: Int, undoneText: Int, onUndo: () -> Unit, onRedo: () -> Unit) {
    if (!history.canUndo && history.redo == null) return
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        BadgedSparkle(badge = "AI", filled = history.redo == null, tint = MaterialTheme.colorScheme.tertiary)
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = stringResource(if (history.redo == null) doneText else undoneText),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.tertiary,
            modifier = Modifier.weight(1f),
        )
        if (history.canUndo) TextButton(onClick = onUndo) { Text(text = stringResource(R.string.ai_cleanup_undo)) }
        if (history.redo != null) TextButton(onClick = onRedo) { Text(text = stringResource(R.string.ai_cleanup_redo)) }
    }
}

private fun rejectionText(rejection: AiTextGuard.Rejection): Int = when (rejection) {
    AiTextGuard.Rejection.EMPTY -> R.string.ai_cleanup_rejected_empty
    AiTextGuard.Rejection.LINE_BREAK -> R.string.ai_cleanup_rejected_line_break
    AiTextGuard.Rejection.TOO_LONG -> R.string.ai_cleanup_rejected_too_long
    AiTextGuard.Rejection.PLACEHOLDERS -> R.string.ai_cleanup_rejected_placeholders
    AiTextGuard.Rejection.NO_WORDS -> R.string.ai_cleanup_rejected_no_words
    AiTextGuard.Rejection.RECOGNITION -> R.string.ai_cleanup_rejected_recognition
}

internal fun failureText(failure: AiFailure): Int = when (failure) {
    AiFailure.BUSY -> R.string.ai_cleanup_failed_busy
    AiFailure.DAILY_LIMIT -> R.string.ai_cleanup_failed_limit
    AiFailure.TIMEOUT -> R.string.ai_cleanup_failed_timeout
    AiFailure.UNSAFE -> R.string.ai_cleanup_failed_unsafe
    AiFailure.NOT_READY -> R.string.ai_cleanup_failed_not_ready
    AiFailure.LEFT_APP, AiFailure.OTHER -> R.string.ai_cleanup_failed_other
}
