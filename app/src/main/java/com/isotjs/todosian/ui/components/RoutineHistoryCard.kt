package com.isotjs.todosian.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.isotjs.todosian.R
import com.isotjs.todosian.data.model.Todo
import com.isotjs.todosian.data.settings.AppSettings
import com.isotjs.todosian.utils.MarkdownParser
import com.isotjs.todosian.utils.RoutineHistory
import com.isotjs.todosian.utils.TaskTree
import java.time.LocalDate
import java.time.temporal.ChronoUnit

/** The day the repeating task [todo] was last done, as its row shows it; null when that is off or unknown. */
internal fun lastDoneOf(todo: Todo, tree: TaskTree?, settings: AppSettings): LocalDate? =
    if (tree == null || !settings.lastDoneShown || !settings.enableTasksPluginSupport) null else RoutineHistory.daysOf(todo, tree).firstOrNull()

/** "last done 5 weeks ago". */
@Composable
internal fun lastDoneLabel(day: LocalDate, today: LocalDate): String {
    val days = ChronoUnit.DAYS.between(day, today).toInt()
    return when {
        days <= 0 -> stringResource(R.string.last_done_today)
        days == 1 -> stringResource(R.string.last_done_yesterday)
        days < 14 -> pluralStringResource(R.plurals.last_done_days, days, days)
        days < 61 -> (days / 7).let { pluralStringResource(R.plurals.last_done_weeks, it, it) }
        days < 730 -> ChronoUnit.MONTHS.between(day, today).toInt().coerceAtLeast(2).let { pluralStringResource(R.plurals.last_done_months, it, it) }
        else -> ChronoUnit.YEARS.between(day, today).toInt().coerceAtLeast(1).let { pluralStringResource(R.plurals.last_done_years, it, it) }
    }
}

/** In the edit sheet: when the repeating task was done before, and a rhythm that fits better. */
@Composable
internal fun RoutineHistoryCard(
    todo: Todo?,
    tree: TaskTree?,
    meta: MarkdownParser.TasksMeta,
    onMetaChange: (MarkdownParser.TasksMeta) -> Unit,
    settings: AppSettings,
) {
    if (todo == null || tree == null) return
    val days = remember(todo, tree) { RoutineHistory.daysOf(todo, tree) }
    if (days.isEmpty()) return
    val today = LocalDate.now()
    val suggested = remember(days, meta.recurrence, settings.suggestInterval) {
        if (settings.suggestInterval) RoutineHistory.suggest(meta.recurrence, days) else null
    }
    if (!settings.lastDoneShown && suggested == null) return

    Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth().padding(top = 12.dp)) {
        if (settings.lastDoneShown) {
            Column {
                Text(text = lastDoneLabel(days.first(), today).replaceFirstChar { it.uppercase() }, style = MaterialTheme.typography.bodyMedium)
                val shown = days.take(RoutineHistory.SHOWN_TIMES)
                if (shown.size > 1) {
                    val labels = shown.map { dayLabel(it, today) }
                    Text(
                        text = labels.joinToString(" · "),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
        if (suggested != null) {
            HintCard(text = stringResource(R.string.interval_suggestion, recurrenceSummary(suggested.copy(whenDone = false).text))) {
                FixChip(stringResource(R.string.interval_suggestion_apply)) { onMetaChange(meta.copy(recurrence = suggested.text)) }
            }
        }
    }
}
