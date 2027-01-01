package com.isotjs.todosian.ui.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconToggleButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.isotjs.todosian.R
import com.isotjs.todosian.data.FileRepository
import com.isotjs.todosian.ui.components.filterGroupTitle
import com.isotjs.todosian.utils.FilterBar
import com.isotjs.todosian.utils.FilterBarSettings
import com.isotjs.todosian.utils.FilterChipItem
import com.isotjs.todosian.utils.FilterSelection
import com.isotjs.todosian.utils.SavedView
import com.isotjs.todosian.utils.SavedViews
import com.isotjs.todosian.utils.TagDefinitionParser
import com.isotjs.todosian.utils.TagDefinitions
import com.isotjs.todosian.utils.TagFilter

private data class FilterSources(val definitions: List<TagDefinitions>, val views: List<SavedView>)

/** Per device: the favorites of the filter bar and the order of its chips. */
@Composable
internal fun FilterBarDialog(
    fileRepository: FileRepository,
    current: FilterBarSettings,
    onChange: (FilterBarSettings) -> Unit,
    onDismiss: () -> Unit,
) {
    val sources by produceState<FilterSources?>(initialValue = null) {
        val folders = (listOfNotNull(fileRepository.getFolderUri()) + fileRepository.getExtraFolderUris()).distinct()
        value = FilterSources(
            definitions = folders.map { TagDefinitionParser.parse(fileRepository.readTagNote(it)) },
            views = SavedViews.forVault(fileRepository.getSavedViews(), shownVault = null),
        )
    }
    var settings by remember { mutableStateOf(current) }
    fun update(next: FilterBarSettings) {
        settings = next
        onChange(next)
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(text = stringResource(R.string.settings_filter_bar)) },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                Text(
                    text = stringResource(R.string.settings_filter_bar_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                val loaded = sources
                if (loaded == null) {
                    CircularProgressIndicator(modifier = Modifier.padding(top = 16.dp).size(24.dp))
                } else {
                    OrderSection(loaded, settings, ::update)
                    FavoriteSection(loaded, settings, ::update)
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(text = stringResource(R.string.action_ok)) }
        },
    )
}

@Composable
private fun OrderSection(sources: FilterSources, settings: FilterBarSettings, onChange: (FilterBarSettings) -> Unit) {
    val chips = remember(sources, settings) { FilterBar.available(sources.definitions, sources.views, settings) }
    SectionTitle(stringResource(R.string.settings_filter_bar_order))
    chips.forEachIndexed { index, chip ->
        val title = when (chip) {
            is FilterChipItem.View -> "★ ${chip.view.name}"
            is FilterChipItem.Tag -> "★ ${chip.icon} ${chip.term.label}"
            is FilterChipItem.Group -> filterGroupTitle(chip)
        }
        SettingLine(title) {
            OrderButtons(
                title = title,
                onUp = { onChange(settings.move(chips, index, -1)) }.takeIf { index > 0 },
                onDown = { onChange(settings.move(chips, index, 1)) }.takeIf { index < chips.lastIndex },
            )
        }
    }
}

/** Moves an entry of a list by one place; null where there is no further one. */
@Composable
internal fun OrderButtons(title: String, onUp: (() -> Unit)?, onDown: (() -> Unit)?) {
    IconButton(onClick = { onUp?.invoke() }, enabled = onUp != null) {
        Icon(Icons.Filled.KeyboardArrowUp, contentDescription = stringResource(R.string.settings_filter_bar_up, title))
    }
    IconButton(onClick = { onDown?.invoke() }, enabled = onDown != null) {
        Icon(Icons.Filled.KeyboardArrowDown, contentDescription = stringResource(R.string.settings_filter_bar_down, title))
    }
}

@Composable
private fun FavoriteSection(sources: FilterSources, settings: FilterBarSettings, onChange: (FilterBarSettings) -> Unit) {
    val terms = remember(sources) { TagFilter.termsFor(emptyList(), sources.definitions) { true } }
    if (sources.views.isNotEmpty()) {
        SectionTitle(stringResource(R.string.settings_filter_bar_favorites, stringResource(R.string.keyword_editor_views)))
        sources.views.forEach { view ->
            val key = FilterSelection.viewKeyOf(view)
            FavoriteLine(view.name, key !in settings.hiddenViews) { onChange(settings.toggleView(key)) }
        }
    }
    terms.groupBy { it.group }.forEach { (group, groupTerms) ->
        SectionTitle(stringResource(R.string.settings_filter_bar_favorites, group ?: stringResource(R.string.filter_group_other)))
        groupTerms.forEach { term ->
            FavoriteLine(term.label, term.key in settings.favoriteTags) { onChange(settings.toggleTag(term.key)) }
        }
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(text = text, style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = 16.dp, bottom = 4.dp))
}

@Composable
private fun FavoriteLine(title: String, favorite: Boolean, onToggle: () -> Unit) {
    SettingLine(title) {
        IconToggleButton(checked = favorite, onCheckedChange = { onToggle() }) {
            Icon(
                imageVector = if (favorite) Icons.Filled.Star else Icons.Filled.StarBorder,
                contentDescription = stringResource(R.string.settings_filter_bar_favorite, title),
            )
        }
    }
}

@Composable
internal fun SettingLine(
    title: String,
    style: TextStyle = MaterialTheme.typography.bodyMedium,
    actions: @Composable () -> Unit,
) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        Text(
            text = title,
            style = style,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        actions()
    }
}
