package com.isotjs.todosian.ui.components

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.isotjs.todosian.data.model.Todo
import com.isotjs.todosian.data.settings.AppSettings
import com.isotjs.todosian.utils.DateChecks
import com.isotjs.todosian.utils.MarkdownParser
import com.isotjs.todosian.utils.ParentTagChange
import com.isotjs.todosian.utils.PassOn
import com.isotjs.todosian.utils.RelatedMoves
import com.isotjs.todosian.utils.SubtaskEdit
import com.isotjs.todosian.utils.SubtaskOrder
import com.isotjs.todosian.utils.SubtaskPlan
import com.isotjs.todosian.utils.SubtaskSources
import com.isotjs.todosian.utils.SubtaskStep
import com.isotjs.todosian.utils.SubtaskSuggestion
import com.isotjs.todosian.utils.SubtaskSuggestions
import com.isotjs.todosian.utils.SubtaskWords
import com.isotjs.todosian.utils.TagDefinitions
import com.isotjs.todosian.utils.TagDisplay
import com.isotjs.todosian.utils.TagDisplaySettings
import com.isotjs.todosian.utils.TagText
import com.isotjs.todosian.utils.TaskText
import com.isotjs.todosian.utils.TaskTree
import com.isotjs.todosian.utils.ai.AiPlan
import com.isotjs.todosian.utils.ai.AiTagsPrompt
import com.isotjs.todosian.utils.ai.AiTextHistory
import com.isotjs.todosian.utils.edited
import com.isotjs.todosian.utils.toMeta
import java.time.LocalDate

/**
 * A task while it is split into subtasks: what it hands on and its steps as they will be written.
 * Nothing reaches the note before [edit] is saved.
 */
@Stable
internal class SubtaskPlanState(private var settings: AppSettings) : DragOrder {
    var definitions by mutableStateOf(TagDefinitions.EMPTY)
        private set
    var parentText by mutableStateOf("")
        private set
    var parentItems by mutableStateOf(emptyList<PassOn>())
        private set

    private var parent by mutableStateOf<Todo?>(null)
    private var parentMeta by mutableStateOf(MarkdownParser.TasksMeta())
    private var parentEdited by mutableStateOf(false)
    private var moveAbove = false

    /** The task as it is with the changes made here; null while it is not in a note yet. */
    val currentParent: Todo? get() = parent?.edited(parentText, parentMeta)

    /** The open subtasks, those of the note first. */
    var steps by mutableStateOf(emptyList<SubtaskStep>())
        private set
    var doneCount by mutableIntStateOf(0)
        private set

    /** What steps can be suggested from; empty until it is read. */
    var sources by mutableStateOf(SubtaskSources())

    /** What the AI suggested, also what was taken since; null until it was asked. */
    var aiPlan by mutableStateOf<AiPlan?>(null)

    /** What the task and its steps were before each AI suggestion taken, for "Undo". */
    var aiHistory by mutableStateOf(AiTextHistory<Snapshot>())
        private set

    /** The words in the "next step" field. */
    var newWords by mutableStateOf("")

    var tree: TaskTree? = null
        private set
    private var removed by mutableStateOf(emptyList<Todo>())
    private var choices by mutableStateOf(SubtaskPlan.decodeChoices(settings.subtaskTagChoices))
    private var chosenHere by mutableStateOf(emptyMap<String, Boolean>())

    // Steps whose words changed since tag words and dates were last looked for in them.
    private var unsettled = emptySet<Long>()
    private var addedAs = emptyMap<Long, String>()
    private var nextId = 0L

    val parentTitle: String get() = titleOf(parentText)

    val isChanged: Boolean
        get() = parentEdited || newWords.isNotBlank() || removed.isNotEmpty() ||
            steps.any { it.existing == null || it.isChanged } || SubtaskOrder.isChanged(steps)

    private val order: SubtaskOrder get() = SubtaskOrder(steps, tree, parent?.lineIndex)

    /**
     * Starts with the open subtasks of [parent]. [lines] is the note as it will be with the changes
     * chosen for them elsewhere, e.g. their dates moved along with the task's.
     */
    fun load(parent: Todo, tree: TaskTree, definitions: TagDefinitions, lines: List<String>? = null) {
        this.tree = tree
        this.parent = parent
        parentMeta = parent.toMeta()
        this.definitions = definitions
        val moved = lines?.let { MarkdownParser.parse(it, settings.toTaskMarkers()) }?.associateBy { it.lineIndex }.orEmpty()
        val subtasks = tree.subtasksOf(parent)
        doneCount = subtasks.count { it.isDone && !it.isCancelled }
        steps = subtasks.filter { !it.isDone }.map { todo ->
            SubtaskStep.of(nextId++, todo.text, (moved[todo.lineIndex] ?: todo).toMeta(), definitions, todo)
        }
        setParent(parent.text, parent.dueDate, definitions)
    }

    /** The task as the edit sheet holds it, not saved yet. */
    fun setDraft(text: String, meta: MarkdownParser.TasksMeta, definitions: TagDefinitions) {
        parentMeta = meta
        setParent(text, meta.dueDate, definitions)
    }

    /** The task was edited from here; written together with its steps. */
    fun editParent(edit: TaskEdit) {
        steps = SubtaskPlan.afterParentEdit(steps, parentMeta, edit.meta, edit.moves.shiftSubtasks, edit.tagChange)
        parentEdited = true
        moveAbove = moveAbove || edit.moves.moveParent
        setDraft(edit.text, edit.meta, definitions)
    }

    /** The subtasks of the note that a [change] of the task's tags is about. */
    fun affectedBy(change: ParentTagChange): List<Todo> = SubtaskPlan.affected(steps, change).mapNotNull { it.existing }

    /** The task's own text or date changed: new steps get what it has now, those of the note stay. */
    fun setParent(text: String, due: String?, definitions: TagDefinitions) {
        if (definitions != this.definitions) {
            this.definitions = definitions
            steps = steps.map { it.splitBy(definitions) }
        }
        val before = parentItems
        val now = SubtaskPlan.passable(text, due, definitions)
        parentText = text
        parentItems = now
        val gone = before.filter { old -> isOn(old) && now.none { it.key == old.key && it.due == old.due } }
        val added = now.filter { new -> isOn(new) && before.none { it.key == new.key && it.due == new.due } }
        if (gone.isEmpty() && added.isEmpty()) return
        steps = steps.map { step ->
            if (step.existing != null) return@map step
            val cleared = gone.fold(step) { acc, item -> SubtaskPlan.take(acc, item, definitions) }
            added.fold(cleared) { acc, item -> SubtaskPlan.give(acc, item, now) }
        }
    }

    fun applyDefinitions(definitions: TagDefinitions) {
        if (definitions != this.definitions) setParent(parentText, dueHandedOn(), definitions)
    }

    fun isOn(item: PassOn): Boolean = chosenHere[item.key] ?: SubtaskPlan.isOnAtFirst(item, choices)

    /** How many steps lack [item] though all should have it, e.g. those written in Obsidian. */
    fun missing(item: PassOn): Int = if (isOn(item)) steps.count { SubtaskPlan.lacks(it, item, parentItems) } else 0

    /**
     * All steps get [item], or lose it when all have it already. Returns the choices to remember;
     * null for the date, which is chosen anew each time.
     */
    fun toggle(item: PassOn): Set<String>? {
        val on = !isOn(item) || missing(item) > 0
        steps = steps.map {
            if (on) SubtaskPlan.give(it, item, parentItems) else SubtaskPlan.take(it, item, definitions)
        }
        chosenHere = chosenHere + (item.key to on)
        if (item.due != null) return null
        choices = choices + (item.choiceKey to on)
        return SubtaskPlan.encodeChoices(choices)
    }

    /** Adds the words of the field, one step per line. */
    fun addNewWords() {
        addSteps(SubtaskWords.lines(newWords))
        newWords = ""
    }

    /** Steps to offer now; those already there are left out. */
    fun suggestions(): List<SubtaskSuggestion> = SubtaskSuggestions.find(parentTitle, sources, taken() + removed.map { it.text })

    /** The AI's suggestions that still fit; null when it was not asked about this task. */
    fun openAiPlan(): AiPlan? {
        val plan = aiPlan ?: return null
        val asked = titleOf(plan.askedText)
        if (parentTitle != asked && parentTitle != plan.clearerText?.let(::titleOf)) return null
        val taken = taken()
        val steps = steps.associateBy { it.id }
        return plan.copy(
            clearerText = plan.clearerText?.takeIf { parentTitle == asked && TaskText.keepsTags(plan.askedText, parentText) },
            steps = plan.steps.filter { step -> taken.none { it.equals(step.words, ignoreCase = true) } },
            parentTags = plan.parentTags.filter { AiTagsPrompt.fits(parentText, it, definitions) },
            stepTags = plan.stepTags.mapNotNull { (id, tags) ->
                val step = steps[id] ?: return@mapNotNull null
                tags.filter { AiTagsPrompt.fits(step.text, it, definitions) }.takeIf { it.isNotEmpty() }?.let { id to it }
            }.toMap(),
        )
    }

    /** Takes these suggestions of the AI: one that was tapped or all of them. */
    fun takeFromAi(plan: AiPlan) {
        aiHistory = aiHistory.cleaned(snapshot())
        // First, so that a step's own tags win over those the task hands on from here.
        plan.steps.forEach { idea -> addStep(idea.words, idea.tags.map { it.tag }) }
        steps = steps.map { step -> plan.stepTags[step.id].orEmpty().fold(step) { acc, item -> SubtaskPlan.give(acc, item, emptyList()) } }
        val text = plan.clearerText?.let { TaskText.withTagsSince(it, plan.askedText, parentText) } ?: parentText
        val tagged = plan.parentTags.fold(text, TaskText::withTag)
        if (tagged == parentText) return
        parentEdited = true
        setParent(tagged, dueHandedOn(), definitions)
    }

    fun undoAi() = restore(aiHistory.undo(snapshot()))

    fun redoAi() = restore(aiHistory.redo(snapshot()))

    private fun restore(step: Pair<Snapshot, AiTextHistory<Snapshot>>?) {
        val (earlier, history) = step ?: return
        aiHistory = history
        parentText = earlier.parentText
        parentItems = SubtaskPlan.passable(earlier.parentText, dueHandedOn(), definitions)
        steps = if (earlier.definitions == definitions) earlier.steps else earlier.steps.map { it.splitBy(definitions) }
        removed = earlier.removed
    }

    private fun snapshot() = Snapshot(parentText, steps, removed, definitions)

    private fun dueHandedOn(): String? = parentItems.firstNotNullOfOrNull { it.due }

    private fun titleOf(text: String): String = TagDisplay.split(text, definitions, TagDisplaySettings()).title

    /** The task and its steps at one moment. */
    data class Snapshot(
        val parentText: String,
        val steps: List<SubtaskStep>,
        val removed: List<Todo>,
        val definitions: TagDefinitions,
    )

    /** The steps as they read now and as they were added: tags and dates recognized in them leave their words. */
    private fun taken(): List<String> = steps.flatMap { listOfNotNull(it.words, addedAs[it.id]) }

    fun addSteps(texts: List<String>) = texts.forEach { addStep(it) }

    private fun addStep(text: String, tags: List<String> = emptyList()) {
        steps = steps + newStep(text, tags)
    }

    /** Adds an empty step after [id] to be written in its details; returns its id. */
    fun addStepAfter(id: Long): Long {
        val step = newStep("")
        steps = order.insertAfter(id, step)
        return step.id
    }

    /** New steps left without words are none. */
    fun dropEmpty() {
        if (steps.any { it.existing == null && it.words.isBlank() }) steps = steps.filter { it.existing != null || it.words.isNotBlank() }
    }

    fun canMove(id: Long, down: Boolean): Boolean = order.passedBy(id, down).isNotEmpty()

    /** The ids of the steps that [id] passes when it moves by one place. */
    override fun passedBy(id: Long, down: Boolean): List<Long> = order.passedBy(id, down).map { it.id }

    /** [id] and the steps that move with it. */
    override fun blockOf(id: Long): Set<Long> = order.blockOf(id).mapTo(HashSet()) { it.id }

    override fun move(id: Long, down: Boolean) {
        steps = order.move(id, down)
    }

    private fun aboveStep(step: SubtaskStep): SubtaskStep? {
        val line = step.existing?.parentLine ?: return null
        return steps.firstOrNull { it.existing?.lineIndex == line }
    }

    /** The task right above [step] as it reads now. */
    fun aboveOf(step: SubtaskStep): Todo? =
        aboveStep(step)?.let { above -> above.existing?.edited(above.text, above.meta) } ?: currentParent

    /** Moves the task right above [step] to its day. */
    fun moveAboveOf(step: SubtaskStep) {
        val day = DateChecks.dayOf(step.meta) ?: return
        val above = aboveStep(step)
        if (above != null) {
            update(above.id) { it.copy(meta = DateChecks.movedTo(it.meta, day)) }
        } else {
            parentEdited = true
            setDraft(parentText, DateChecks.movedTo(parentMeta, day), definitions)
        }
    }

    private fun newStep(text: String, tags: List<String> = emptyList()): SubtaskStep {
        val created = if (settings.enableTasksPluginSupport) LocalDate.now().toString() else null
        val id = nextId++
        if (text.isNotBlank()) addedAs = addedAs + (id to text)
        val written = SubtaskStep.of(id, TagText.join(text, tags), MarkdownParser.TasksMeta(createdDate = created), definitions)
        return parentItems.filter(::isOn).fold(recognized(written)) { acc, item -> SubtaskPlan.give(acc, item, parentItems) }
    }

    fun update(id: Long, change: (SubtaskStep) -> SubtaskStep) {
        steps = steps.map { if (it.id == id) change(it) else it }
    }

    fun wordsOf(id: Long): String = steps.firstOrNull { it.id == id }?.words.orEmpty()

    fun setWords(id: Long, words: String) {
        unsettled = unsettled + id
        update(id) { it.copy(words = words) }
    }

    /** Tag words and dates typed into steps become tags and dates, as when writing a new task. */
    fun settle() {
        if (unsettled.isEmpty()) return
        val ids = unsettled
        unsettled = emptySet()
        steps = steps.map { if (it.id in ids) recognized(it) else it }
    }

    /** [step] with its tag [item] also on all others; in a group with one value it replaces theirs. */
    fun giveToAll(item: PassOn) {
        val group = item.group
        val term = item.term
        steps = steps.map { step ->
            when {
                SubtaskPlan.has(step, item) -> step
                group != null && term != null && group.exclusive -> SubtaskPlan.set(step, group, term, definitions)
                else -> step.copy(tags = step.tags + item.tag)
            }
        }
    }

    fun remove(step: SubtaskStep) {
        val existing = step.existing
        if (existing == null) {
            steps = steps.filterNot { it.id == step.id }
            return
        }
        val gone = (listOf(existing) + tree?.subtasksOf(existing).orEmpty()).mapTo(HashSet()) { it.lineIndex }
        removed = removed + existing
        steps = steps.filterNot { it.existing?.lineIndex in gone }
    }

    /** How many subtasks go along when [step] is removed. */
    fun subtasksOf(step: SubtaskStep): Int = step.existing?.let { tree?.subtasksOf(it)?.size } ?: 0

    fun edit(firstDay: LocalDate? = null): SubtaskEdit = SubtaskEdit(
        parentText = parentText.takeIf { parentEdited },
        parentMeta = parentMeta.takeIf { parentEdited && settings.enableTasksPluginSupport },
        steps = SubtaskPlan.planFirst(steps, firstDay),
        removed = removed,
        moveParent = moveAbove && settings.enableTasksPluginSupport,
    )

    /** The words of [step] with their tags and date recognized; its own values win over those handed on. */
    private fun recognized(step: SubtaskStep): SubtaskStep {
        val recognition = TaskInputRecognizer.recognize(
            text = step.words,
            definitions = definitions,
            recognizeTagsAndLists = settings.tagRecognition,
            // A date in the note's own words may be meant as text, as in the edit sheet.
            ignoreDate = step.existing != null || DateChecks.dayOf(step.meta) != null,
            ignoreList = true,
        )
        val (text, meta) = TaskInputRecognizer.build(
            recognition = recognition,
            meta = step.meta,
            removeWords = settings.tagRecognitionRemoveWords,
            tasksPlugin = settings.enableTasksPluginSupport,
            markers = settings.toTaskMarkers(),
        )
        val own = SubtaskStep.of(step.id, text, meta, definitions)
        if (own.words.isBlank()) return step
        val held = SubtaskPlan.passable(step.tags.joinToString(" "), null, definitions)
        return held.fold(step.copy(words = own.words, tags = own.tags, meta = own.meta)) { acc, item -> SubtaskPlan.give(acc, item, held) }
    }
}

/** The overview opened for [task] of a list, with what its edit sheet held at that moment. */
internal class OpenSubtaskPlan private constructor(
    val task: Todo,
    val state: SubtaskPlanState,
    /** Opened to add a subtask: the cursor goes to the empty row. */
    val addStep: Boolean,
    /** Opened to edit a task that has others above or below it. */
    val isEdit: Boolean,
    /** The step to show right away. */
    val openStep: Long?,
    private val draftText: String?,
    private val draftMeta: MarkdownParser.TasksMeta?,
    private val moveParent: Boolean,
) {
    val isChanged: Boolean get() = state.isChanged || draftText != null

    /** What to write: the steps, and the task itself when the edit sheet changed it. */
    fun edit(tasksPlugin: Boolean): SubtaskEdit {
        val edit = state.edit()
        val moves = edit.moveParent || (moveParent && tasksPlugin)
        // Edited once more from the overview: that is what counts.
        if (edit.parentText != null) return edit.copy(moveParent = moves)
        return edit.copy(parentText = draftText, parentMeta = draftMeta.takeIf { tasksPlugin }, moveParent = moves)
    }

    companion object {
        fun forTask(settings: AppSettings, todo: Todo, tree: TaskTree, definitions: TagDefinitions): OpenSubtaskPlan =
            OpenSubtaskPlan(todo, SubtaskPlanState(settings).apply { load(todo, tree, definitions) }, true, false, null, null, null, false)

        /**
         * To edit [todo] together with the tasks above and below it, opened at [todo]; null when there
         * are none that are open.
         */
        fun forEdit(settings: AppSettings, todo: Todo, tree: TaskTree, definitions: TagDefinitions): OpenSubtaskPlan? {
            val top = tree.openFamilyOf(todo) ?: return null
            val state = SubtaskPlanState(settings).apply { load(top, tree, definitions) }
            val step = state.steps.firstOrNull { it.existing?.lineIndex == todo.lineIndex }
            return OpenSubtaskPlan(top, state, false, true, step?.id, null, null, false)
        }

        /** From the edit sheet: its [text], [meta] and [moves] are saved together with the subtasks. */
        fun forDraft(
            settings: AppSettings,
            todo: Todo,
            tree: TaskTree,
            definitions: TagDefinitions,
            lines: List<String>,
            text: String,
            meta: MarkdownParser.TasksMeta,
            moves: RelatedMoves,
        ): OpenSubtaskPlan {
            val shifted = lines.takeIf { moves.shiftSubtasks && settings.enableTasksPluginSupport }?.let {
                DateChecks.applyMoves(it, todo.lineIndex, todo.toMeta(), meta, moves.copy(moveParent = false), settings.toTaskMarkers())
            }
            val state = SubtaskPlanState(settings).apply {
                load(todo, tree, definitions, shifted)
                setDraft(text, meta, definitions)
            }
            val changed = text != todo.text || meta != todo.toMeta().copy(id = meta.id)
            return OpenSubtaskPlan(todo, state, false, false, null, text.takeIf { changed }, meta.takeIf { changed }, moves.moveParent)
        }
    }
}
