package com.isotjs.todosian.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.InputChip
import androidx.compose.material3.InputChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.rememberUpdatedState
import kotlinx.coroutines.delay
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import com.isotjs.todosian.R
import com.isotjs.todosian.utils.DateMatch
import com.isotjs.todosian.utils.DateWords
import com.isotjs.todosian.utils.HeldDate
import com.isotjs.todosian.utils.ListHit
import com.isotjs.todosian.utils.ListRecognition
import com.isotjs.todosian.utils.MarkdownParser
import com.isotjs.todosian.utils.NaturalDates
import com.isotjs.todosian.utils.REMINDER_MARKER
import com.isotjs.todosian.utils.TagDefinitions
import com.isotjs.todosian.utils.TagDisplay
import com.isotjs.todosian.utils.TagGroup
import com.isotjs.todosian.utils.TagHit
import com.isotjs.todosian.utils.TagRecognition
import com.isotjs.todosian.utils.TagTerm
import com.isotjs.todosian.utils.TagText
import com.isotjs.todosian.utils.TaskMarkers
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

/**
 * What a new task's words say besides the task: a list ("@Haushalt", "auf die Einkaufsliste"),
 * a date ("morgen 17 Uhr") and tags of the tag note ("5 Minuten", "Michael"). Found in this order,
 * each on the text without the earlier ones, so "in 2 Stunden" stays a time.
 */
data class TaskRecognition(
    val list: ListHit?,
    val date: DateMatch?,
    val tags: List<TagHit>,
    /** The text without list and date words; the tag hits point into this text. */
    val baseText: String,
)

object TaskInputRecognizer {
    fun recognize(
        text: String,
        definitions: TagDefinitions,
        listNames: List<String> = emptyList(),
        recognizeTagsAndLists: Boolean,
        ignoreDate: Boolean,
        ignoreList: Boolean = false,
        ignoredTags: Set<String> = emptySet(),
        now: LocalDateTime = LocalDateTime.now(),
    ): TaskRecognition {
        val list = if (recognizeTagsAndLists && !ignoreList) ListRecognition.find(text, listNames) else null
        val withoutList = list?.let { ListRecognition.remove(text, it) } ?: text
        val date = if (ignoreDate) null else NaturalDates.find(withoutList, now)
        val base = date?.text ?: withoutList
        val tags = if (recognizeTagsAndLists) {
            TagRecognition.find(base, definitions).filter { it.term.primaryTag !in ignoredTags }
        } else {
            emptyList()
        }
        return TaskRecognition(list, date, tags, base)
    }

    /** The task text and meta to save. */
    fun build(
        recognition: TaskRecognition,
        meta: MarkdownParser.TasksMeta,
        removeWords: Boolean,
        tasksPlugin: Boolean,
        markers: TaskMarkers,
    ): Pair<String, MarkdownParser.TasksMeta> {
        val text = TagRecognition.apply(recognition.baseText, recognition.tags, removeWords)
        return applyRecognizedDate(recognition.date?.copy(text = text), text, meta, tasksPlugin, markers)
    }
}

/**
 * Moves a date found in the text into the task: always as 📅 due date, with a time also as ⏰
 * reminder on that day ("heute 14 Uhr" = due today, reminder 14:00). Obsidian Tasks dates have no
 * time, so the ⏰ carries it. Without Obsidian Tasks support the markers go into the text itself.
 */
internal fun applyRecognizedDate(
    match: DateMatch?,
    text: String,
    meta: MarkdownParser.TasksMeta,
    tasksPlugin: Boolean,
    markers: TaskMarkers,
): Pair<String, MarkdownParser.TasksMeta> {
    if (match == null) return text to meta
    val reminder = match.dateTime?.let { MarkdownParser.formatReminder(it) }
    return if (tasksPlugin) {
        match.text to meta.copy(reminder = reminder ?: meta.reminder, dueDate = meta.dueDate ?: match.date.toString())
    } else {
        // ⏰ stays right behind the text, the date fields follow.
        val suffix = listOfNotNull(reminder?.let { "$REMINDER_MARKER $it" }, "${markers.due} ${match.date}").joinToString(" ")
        "${match.text} $suffix" to meta
    }
}

/** A star with "#" on the text field's edge: turns finding tags (and lists) in the words on or off. */
@Composable
fun RecognitionToggle(enabled: Boolean, onToggle: () -> Unit) {
    val description = stringResource(
        if (enabled) R.string.recognition_toggle_on else R.string.recognition_toggle_off,
    )
    EdgeIconButton(onClick = onToggle, selected = enabled, description = description) {
        BadgedSparkle(
            badge = "#",
            filled = enabled,
            tint = if (enabled) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/**
 * True when [cleaned] still says the same list, date, time and tags as [original]: the AI cleanup
 * must only drop filler words, so a result that changes what the words mean is not used.
 */
internal fun keepsRecognized(
    original: String,
    cleaned: String,
    recognize: (text: String, now: LocalDateTime) -> TaskRecognition,
): Boolean {
    val now = LocalDateTime.now()
    val before = recognize(original, now)
    val after = recognize(cleaned, now)
    return before.list?.name == after.list?.name &&
        before.date?.date == after.date?.date &&
        before.date?.time == after.date?.time &&
        before.tags.map { it.term.primaryTag }.toSet() == after.tags.map { it.term.primaryTag }.toSet()
}

/**
 * Where in [text] the words are that become a list, a date or a tag ("auf die Einkaufsliste",
 * "morgen 17 Uhr", "Energie niedrig"), so the AI does not get them and can't drop them. With a
 * second date in the text ("Dienstag, nein Mittwoch") the dates stay: the AI needs both to see
 * which one counts, and the result is checked afterwards.
 */
internal fun protectedWords(
    text: String,
    recognize: (text: String, now: LocalDateTime) -> TaskRecognition,
): List<IntRange> {
    val now = LocalDateTime.now()
    val recognition = recognize(text, now)
    val ranges = mutableListOf<IntRange>()
    fun isFree(range: IntRange) = ranges.none { it.first <= range.last && range.first <= it.last }

    recognition.list?.let { hit -> if (hit.end <= text.length && hit.start < hit.end) ranges += hit.start until hit.end }
    recognition.date?.let { found ->
        val match = NaturalDates.find(text, now) ?: return@let
        if (match.date != found.date || match.time != found.time || NaturalDates.find(match.text, now) != null) return@let
        match.ranges.forEach { range ->
            val start = DateWords.before.find(text.substring(0, range.first))?.range?.first ?: range.first
            if (isFree(start..range.last)) ranges += start..range.last
        }
    }
    // Tag hits point into the text without list and date words; find their words in the full text,
    // as whole words: "5 Minuten" is not the end of "15 Minuten".
    recognition.tags.sortedBy { it.start }.forEach { hit ->
        if (hit.end > recognition.baseText.length) return@forEach
        val phrase = Regex.escape(recognition.baseText.substring(hit.start, hit.end))
        Regex("""(?<![\p{L}\p{N}_#/])$phrase(?![\p{L}\p{N}_])""").findAll(text).map { it.range }.firstOrNull(::isFree)
            ?.let { ranges += it }
    }
    return ranges.sortedBy { it.first }
}

/** The date found in the words. A tap picks another one ([onPick]), ✕ keeps the words as text. */
@Composable
fun RecognizedDateChip(match: DateMatch, onIgnore: (() -> Unit)?, onPick: ((LocalDate, LocalTime?) -> Unit)? = null) {
    val context = LocalContext.current
    val noTime = stringResource(R.string.category_tasks_due_no_time)
    val locale = LocalConfiguration.current.locales[0]
    val dateText = match.date.format(DateTimeFormatter.ofPattern("EEE d. MMM", locale))
    val label = match.time?.let { time ->
        stringResource(R.string.category_recognized_reminder, dateText, time.format(DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT).withLocale(locale)))
    } ?: stringResource(R.string.category_recognized_due, dateText)
    RemovableChip(
        label = label,
        onRemove = onIgnore,
        onClick = onPick?.let { pick -> { showDueDatePicker(context, match.date, match.time, noTime, pick) } },
    )
}

/** Keywords of the tag note already set in [text] as tags, in the note's order. */
internal fun tagsSetIn(text: String, definitions: TagDefinitions): List<Pair<TagGroup, TagTerm>> =
    definitions.groups.flatMap { group -> group.terms.filter { TagText.hasTerm(text, it) }.map { group to it } }

/**
 * One chip with its symbol per tag of the task, e.g. "⏱ 5 Min": the tags already in the text
 * ([set]) and those still written as words ([hits]). A tap offers the other values of the tag's
 * group, ✕ leaves the tag out.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun RecognizedTagChips(
    hits: List<TagHit>,
    onRemove: (TagHit) -> Unit,
    modifier: Modifier = Modifier,
    set: List<Pair<TagGroup, TagTerm>> = emptyList(),
    onRemoveSet: (TagGroup, TagTerm) -> Unit = { _, _ -> },
    onSwap: (hit: TagHit, new: TagTerm) -> Unit,
    onSwapSet: (group: TagGroup, old: TagTerm, new: TagTerm) -> Unit,
) {
    if (hits.isEmpty() && set.isEmpty()) return
    val taken = set.map { it.second }.toSet() + hits.map { it.term }
    FlowRow(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        set.forEach { (group, term) ->
            TagChip(group, term, taken, onRemove = { onRemoveSet(group, term) }, onSwap = { new -> onSwapSet(group, term, new) })
        }
        hits.forEach { hit ->
            TagChip(hit.group, hit.term, taken, onRemove = { onRemove(hit) }, onSwap = { new -> onSwap(hit, new) })
        }
    }
}

/** One tag of the task; its menu holds the values of the group that no other chip shows ([taken]). */
@Composable
private fun TagChip(group: TagGroup, term: TagTerm, taken: Set<TagTerm>, onRemove: () -> Unit, onSwap: (TagTerm) -> Unit) {
    var open by remember { mutableStateOf(false) }
    val choices = group.terms.filter { it == term || it !in taken }
    Box {
        RemovableChip(
            label = "${TagDisplay.iconFor(group)} ${term.label}",
            onRemove = onRemove,
            onClick = { if (choices.size > 1) open = true },
            removeDescription = stringResource(R.string.category_tasks_remove_value, term.label),
        )
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            choices.forEach { choice ->
                DropdownMenuItem(
                    text = { Text(text = choice.label) },
                    trailingIcon = if (choice == term) {
                        { Icon(Icons.Filled.Check, contentDescription = null) }
                    } else {
                        null
                    },
                    onClick = {
                        open = false
                        if (choice != term) onSwap(choice)
                    },
                )
            }
        }
    }
}

/**
 * The text of a new task while it is written: the [words] in the text field, the [date] words
 * taken out of it ([DateWords]) and the [tags] of the tag note ([TagText.split]), which both show
 * as chips instead of in the field. [text] is all together, as it is saved. Positions in [field]
 * are the same in [text], since date and tags follow.
 */
@Stable
internal class TaskDraft(initial: String) {
    /** Everything the draft holds, to come back to it with "Undo". */
    data class Snapshot(val words: String, val date: List<String>, val tags: List<String>, val writtenDate: List<String> = date)

    var words by mutableStateOf(initial)
        private set
    var date by mutableStateOf(emptyList<String>())
        private set

    /** The date words as written; [date] differs from them once another date was picked. */
    private var writtenDate by mutableStateOf(emptyList<String>())
    var tags by mutableStateOf(emptyList<String>())
        private set
    var field by mutableStateOf(TextFieldValue(initial, TextRange(initial.length)))
        private set

    val text: String get() = TagText.join(DateWords.join(words, date), tags)

    /** [text] with the field's cursor, for turning tag words into tags. */
    val value: TextFieldValue get() = TextFieldValue(text, this.field.selection, this.field.composition)

    val snapshot: Snapshot get() = Snapshot(words, date, tags, writtenDate)

    /** A change typed or dictated in the field. A date written now replaces the one taken out. */
    fun type(value: TextFieldValue) {
        if (value.text != words) date = DateWords.keep(words, value.text, date, LocalDateTime.now())
        words = value.text
        field = value
    }

    /** New words from the AI cleanup, the cursor at their end; date and tags stay. */
    fun replaceWords(newWords: String) {
        type(TextFieldValue(newWords, TextRange(newWords.length)))
    }

    fun restore(snapshot: Snapshot) {
        words = snapshot.words
        date = snapshot.date
        writtenDate = snapshot.writtenDate
        tags = snapshot.tags
        field = TextFieldValue(words, TextRange(words.length))
    }

    /** Takes the date words out of the field, where one date is clear ([DateWords.hold]). */
    fun holdDate() {
        if (date.isNotEmpty()) return
        val held = DateWords.hold(words, LocalDateTime.now()) ?: return
        restore(Snapshot(held.words, held.date, tags))
    }

    /** Puts the date words back into the field, as they were written. */
    fun releaseDate() {
        if (date.isNotEmpty()) restore(Snapshot(DateWords.join(words, writtenDate), emptyList(), tags))
    }

    /** A date picked on the chip takes the place of the one in the words. */
    fun pickDate(day: LocalDate, time: LocalTime?) {
        val now = LocalDateTime.now()
        val held = if (date.isNotEmpty()) HeldDate(words, writtenDate) else DateWords.take(words, now) ?: HeldDate(words, emptyList())
        restore(Snapshot(held.words, DateWords.of(day, time), tags, held.date))
    }

    /**
     * A new whole [full] text: its tags of [definitions] go to the chips, the date words taken out
     * before stay out (or are gone if [full] no longer has them), the rest goes to the field.
     */
    fun setText(full: String, definitions: TagDefinitions, cursor: Int = full.length) {
        val (parts, at) = parted(full, cursor, definitions)
        words = parts.words
        date = parts.date
        writtenDate = parts.writtenDate
        tags = parts.tags
        field = TextFieldValue(parts.words, TextRange(at))
    }

    private fun parted(full: String, cursor: Int, definitions: TagDefinitions): Pair<Snapshot, Int> {
        val split = TagText.split(full, cursor, definitions)
        val held = DateWords.rangeIn(split.words, date) ?: return Snapshot(split.words, emptyList(), split.tags) to split.cursor
        // The space before the date words goes with them.
        val start = if (held.first > 0) held.first - 1 else held.first
        val end = held.last + 1
        val at = if (split.cursor >= end) split.cursor - (end - start) else split.cursor.coerceAtMost(start)
        return Snapshot(split.words.removeRange(start, end), date, split.tags, writtenDate) to at
    }

    /**
     * Tags of newly read [definitions] that are still in the words go to the chips. When nothing
     * moves the field stays untouched: replacing it while typing restarts the keyboard's input.
     */
    fun applyDefinitions(definitions: TagDefinitions) {
        val full = text
        val cursor = field.selection.end.coerceAtMost(full.length)
        if (parted(full, cursor, definitions).first == snapshot) return
        setText(full, definitions, cursor)
    }
}

/** The field's value for [text]: the typed one with its cursor, or [text] with the cursor at the end. */
internal fun fieldValueFor(field: TextFieldValue, text: String): TextFieldValue =
    if (field.text == text) field else TextFieldValue(text, TextRange(text.length))

/** A typed change in a task's text field, kept on one line. */
internal fun oneLineValue(typed: TextFieldValue): TextFieldValue {
    val oneLine = TaskTextField.oneLine(typed.text)
    return if (oneLine == typed.text) typed else TextFieldValue(oneLine, TextRange(typed.selection.end.coerceAtMost(oneLine.length)))
}

/**
 * True when [typed] is [previous] plus one space or punctuation mark typed at the cursor, the
 * end of a word on the keyboard. Dictation inserts whole words and is left alone: changing the
 * text under it stops the microphone.
 */
internal fun endsTypedWord(previous: String, typed: TextFieldValue): Boolean {
    val text = typed.text
    val at = typed.selection.end - 1
    if (!typed.selection.collapsed || text.length != previous.length + 1 || at !in text.indices) return false
    return !text[at].isLetterOrDigit() && text.removeRange(at, at + 1) == previous
}

/** How long typing must rest after a word before its tag words turn into the tag. */
private const val SETTLE_DELAY_MS = 700L

/**
 * [value] with its tag words turned into tags ([TagRecognition.settle]); with [all] also the last
 * words, as when leaving the field. Null when nothing changes. The map holds the words each tag replaced.
 */
internal fun settleTags(
    value: TextFieldValue,
    definitions: TagDefinitions,
    ignoredTags: Set<String>,
    removeWords: Boolean,
    all: Boolean,
): Pair<TextFieldValue, Map<String, String>>? {
    val settled = TagRecognition.settle(
        text = value.text,
        cursor = value.selection.end,
        definitions = definitions,
        ignoredTags = ignoredTags,
        removeWords = removeWords,
        finishedOnly = !all,
    ) ?: return null
    return TextFieldValue(settled.text, TextRange(settled.cursor)) to settled.replaced
}

/**
 * Turns finished tag words into tags a moment after a word was typed on the keyboard
 * ([wordTyped], see [endsTypedWord]); not while the keyboard still composes a word and never
 * during dictation, where changing the text would stop the microphone.
 */
@Composable
internal fun TagSettleEffect(
    value: TextFieldValue,
    wordTyped: Boolean,
    enabled: Boolean,
    definitions: TagDefinitions,
    ignoredTags: Set<String>,
    removeWords: Boolean,
    onSettled: (TextFieldValue, Map<String, String>) -> Unit,
) {
    val current by rememberUpdatedState(value)
    val latest by rememberUpdatedState(onSettled)
    LaunchedEffect(value.text, wordTyped, enabled, definitions) {
        if (!enabled || !wordTyped || definitions.isEmpty) return@LaunchedEffect
        delay(SETTLE_DELAY_MS)
        val now = current
        if (now.text != value.text || now.composition != null) return@LaunchedEffect
        settleTags(now, definitions, ignoredTags, removeWords, all = false)?.let { (settled, replaced) -> latest(settled, replaced) }
    }
}

/** A chip with ✕. With [onClick] a tap beside the ✕ changes the value, without it the whole chip removes it. */
@Composable
internal fun RemovableChip(
    label: String,
    onRemove: (() -> Unit)?,
    onClick: (() -> Unit)? = null,
    removeDescription: String = stringResource(R.string.category_recognized_ignore),
) {
    InputChip(
        selected = true,
        onClick = { (onClick ?: onRemove)?.invoke() },
        enabled = true,
        label = { Text(text = label) },
        trailingIcon = if (onRemove == null) null else {
            {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(24.dp)
                        .then(
                            if (onClick == null) Modifier
                            else Modifier.clickable(role = Role.Button, onClickLabel = removeDescription, onClick = onRemove),
                        ),
                ) {
                    Icon(Icons.Filled.Close, contentDescription = removeDescription, modifier = Modifier.size(InputChipDefaults.IconSize))
                }
            }
        },
    )
}
