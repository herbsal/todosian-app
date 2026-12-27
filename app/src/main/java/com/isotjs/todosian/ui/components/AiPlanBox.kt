package com.isotjs.todosian.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.AssistChip
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.isotjs.todosian.R
import com.isotjs.todosian.data.ai.AiAnswer
import com.isotjs.todosian.data.ai.AiCleanup
import com.isotjs.todosian.data.ai.orFail
import com.isotjs.todosian.data.settings.AppSettings
import com.isotjs.todosian.data.settings.AppSettingsRepository
import com.isotjs.todosian.utils.PassOn
import com.isotjs.todosian.utils.TagDisplay
import com.isotjs.todosian.utils.TagDisplaySettings
import com.isotjs.todosian.utils.TaskMarkers
import com.isotjs.todosian.utils.ai.AiPlan
import com.isotjs.todosian.utils.ai.AiPlanPart
import com.isotjs.todosian.utils.ai.AiStepIdea
import kotlinx.coroutines.launch

/**
 * Asks Gemini Nano for what is chosen here: clearer words for the task, steps, tags. It only
 * suggests; a tap takes one suggestion or all of them, and "Undo" goes back.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun AiPlanBox(state: SubtaskPlanState, settings: AppSettings, appSettingsRepository: AppSettingsRepository) {
    val status = aiIdeasStatus(settings) ?: return
    val scope = rememberCoroutineScope()
    val question = remember { AiQuestion() }
    var chosen by remember { mutableStateOf(settings.aiPlanParts) }
    val hasTags = !state.definitions.isEmpty
    val parts = if (hasTags) chosen else chosen - AiPlanPart.TAGS
    val open = state.openAiPlan()
    OutlinedCard(modifier = Modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.padding(12.dp)) {
            Text(
                text = "✨ ${stringResource(R.string.ai_plan_title)}",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.tertiary,
            )
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                AiPlanPart.entries.filter { hasTags || it != AiPlanPart.TAGS }.forEach { part ->
                    val on = part in chosen
                    FilterChip(
                        selected = on,
                        onClick = {
                            chosen = if (on) chosen - part else chosen + part
                            appSettingsRepository.setAiPlanParts(chosen)
                        },
                        label = { Text(text = stringResource(partLabel(part))) },
                        leadingIcon = if (on) {
                            { Icon(Icons.Filled.Check, contentDescription = null, modifier = Modifier.size(18.dp)) }
                        } else {
                            null
                        },
                    )
                }
            }
            if (open != null && !open.isEmpty) {
                Ideas(open, state)
            } else if (state.aiPlan?.isEmpty == true && open != null && !question.running) {
                Text(
                    text = stringResource(R.string.ai_plan_none),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            AiHistoryRow(state.aiHistory, R.string.ai_plan_taken, R.string.ai_plan_undone, state::undoAi, state::redoAi)
            AiAskButton(
                label = stringResource(if (open == null) R.string.ai_plan_button else R.string.ai_plan_again),
                failedText = stringResource(R.string.ai_plan_failed),
                status = status,
                question = question,
                enabled = state.parentTitle.isNotBlank() && parts.isNotEmpty(),
                settings = settings,
                appSettingsRepository = appSettingsRepository,
                onAsk = {
                    val markers = settings.toTaskMarkers()
                    scope.launch { askForPlan(state, parts, question, markers) }
                },
            )
        }
    }
}

private fun partLabel(part: AiPlanPart): Int = when (part) {
    AiPlanPart.TITLE -> R.string.ai_plan_part_title
    AiPlanPart.STEPS -> R.string.ai_plan_part_steps
    AiPlanPart.TAGS -> R.string.ai_plan_part_tags
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Ideas(plan: AiPlan, state: SubtaskPlanState) {
    val nothing = AiPlan(plan.askedText)
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            text = stringResource(R.string.ai_plan_source),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.tertiary,
            modifier = Modifier.weight(1f),
        )
        if (plan.count > 1) {
            TextButton(onClick = { state.takeFromAi(plan) }) { Text(text = stringResource(R.string.ai_ideas_take_all)) }
        }
    }
    plan.clearerText?.let { text ->
        val title = TagDisplay.split(text, state.definitions, TagDisplaySettings()).title
        IdeaGroup(stringResource(R.string.ai_plan_for_title)) {
            AssistChip(onClick = { state.takeFromAi(nothing.copy(clearerText = text)) }, label = { Text(text = title) })
        }
    }
    if (plan.parentTags.isNotEmpty()) {
        IdeaGroup(stringResource(R.string.ai_plan_for_parent)) {
            TagChips(plan.parentTags) { state.takeFromAi(nothing.copy(parentTags = listOf(it))) }
        }
    }
    if (plan.steps.isNotEmpty()) {
        IdeaGroup(stringResource(R.string.ai_plan_for_steps)) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                plan.steps.forEach { step -> StepChip(step) { state.takeFromAi(nothing.copy(steps = listOf(step))) } }
            }
        }
    }
    state.steps.forEach { step ->
        val tags = plan.stepTags[step.id] ?: return@forEach
        IdeaGroup(stringResource(R.string.ai_plan_for_step, step.words)) {
            TagChips(tags) { state.takeFromAi(nothing.copy(stepTags = mapOf(step.id to listOf(it)))) }
        }
    }
}

@Composable
private fun IdeaGroup(title: String, content: @Composable ColumnScope.() -> Unit) {
    Column(modifier = Modifier.padding(top = 4.dp)) {
        Text(text = title, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        content()
    }
}

@Composable
private fun StepChip(step: AiStepIdea, onClick: () -> Unit) {
    AssistChip(
        onClick = onClick,
        label = {
            Column(modifier = Modifier.padding(vertical = 4.dp)) {
                Text(text = "+ ${step.words}")
                if (step.tags.isNotEmpty()) {
                    Text(
                        text = step.tags.map { TagDisplay.labelOf(it.tag, it.group, it.term) }.joinToString(" · "),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.tertiary,
                    )
                }
            }
        },
    )
}

/** One tag suggestion per chip. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun TagChips(tags: List<PassOn>, onTake: (PassOn) -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        tags.forEach { item ->
            AssistChip(onClick = { onTake(item) }, label = { Text(text = "+ ${TagDisplay.labelOf(item.tag, item.group, item.term)}") })
        }
    }
}

/** Asks for one part after the other and shows each as soon as it is there. */
private suspend fun askForPlan(
    state: SubtaskPlanState,
    parts: Set<AiPlanPart>,
    question: AiQuestion,
    markers: TaskMarkers,
) {
    val asked = state.parentText
    val title = state.parentTitle
    val steps = state.steps
    // Asked again: other ideas than those still on screen.
    val known = steps.map { it.words } + state.openAiPlan()?.steps.orEmpty().map { it.words }
    val handedOn = state.parentItems.filter { it.due == null && state.isOn(it) }.map { it.tag }
    question.ask {
        var plan = AiPlan(asked)
        if (AiPlanPart.TITLE in parts) {
            plan = plan.copy(clearerText = AiCleanup.suggestTitle(asked, markers).orFail { return@ask it })
            state.aiPlan = plan
        }
        if (AiPlanPart.STEPS in parts) {
            plan = plan.copy(steps = AiCleanup.suggestSteps(title, known).orFail { return@ask it }.map { AiStepIdea(it) })
            state.aiPlan = plan
        }
        if (AiPlanPart.TAGS in parts) {
            val texts = listOf(plan.clearerText ?: asked) + steps.map { it.text } +
                plan.steps.map { (listOf(it.words) + handedOn).joinToString(" ") }
            val tags = AiCleanup.suggestTags(texts, state.definitions).orFail { return@ask it }
            val ofSteps = tags.drop(1)
            plan = plan.copy(
                parentTags = tags.first(),
                stepTags = steps.mapIndexedNotNull { i, step -> ofSteps[i].takeIf { it.isNotEmpty() }?.let { step.id to it } }.toMap(),
                steps = plan.steps.mapIndexed { i, step -> step.copy(tags = ofSteps[steps.size + i]) },
            )
        }
        state.aiPlan = plan
        AiAnswer.Suggested(plan)
    }
}
