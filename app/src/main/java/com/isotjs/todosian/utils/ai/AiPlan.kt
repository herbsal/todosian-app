package com.isotjs.todosian.utils.ai

import com.isotjs.todosian.utils.PassOn

/** What the AI is asked for when a task is split. */
enum class AiPlanPart { TITLE, STEPS, TAGS }

/** A step the AI suggests, with the tags that fit it. */
data class AiStepIdea(val words: String, val tags: List<PassOn> = emptyList())

/** What the AI suggested for a task; nothing of it counts before it is taken. */
data class AiPlan(
    /** The task as it was asked about. */
    val askedText: String,
    /** The whole task text in clearer words. */
    val clearerText: String? = null,
    val steps: List<AiStepIdea> = emptyList(),
    val parentTags: List<PassOn> = emptyList(),
    /** Tags for steps already there, by their id. */
    val stepTags: Map<Long, List<PassOn>> = emptyMap(),
) {
    val isEmpty: Boolean
        get() = clearerText == null && steps.isEmpty() && parentTags.isEmpty() && stepTags.isEmpty()

    /** How many suggestions there are to tap. */
    val count: Int get() = (if (clearerText == null) 0 else 1) + steps.size + parentTags.size + stepTags.values.sumOf { it.size }
}
