package com.isotjs.todosian.ui.preview

import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Article
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.UriHandler
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.isotjs.todosian.R
import com.isotjs.todosian.data.VaultSync
import com.isotjs.todosian.data.listVaultFiles
import com.isotjs.todosian.data.model.Todo
import com.isotjs.todosian.ui.components.EdgeIconButton
import com.isotjs.todosian.ui.components.PlaceTaskDialog
import com.isotjs.todosian.ui.components.PlacedTask
import com.isotjs.todosian.ui.components.TodosianLoadingIndicator
import com.isotjs.todosian.utils.MarkdownParser
import com.isotjs.todosian.utils.NotePlaces
import com.isotjs.todosian.utils.ObsidianLinks
import com.isotjs.todosian.utils.ObsidianMarkdown
import com.isotjs.todosian.utils.TaskMarkers
import com.mikepenz.markdown.coil3.Coil3ImageTransformerImpl
import com.mikepenz.markdown.compose.components.CurrentComponentsBridge
import com.mikepenz.markdown.compose.components.MarkdownComponent
import com.mikepenz.markdown.compose.components.markdownComponents
import com.mikepenz.markdown.compose.elements.MarkdownCheckBox
import com.mikepenz.markdown.m3.Markdown
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** A note to show in the preview; with [todo] it opens at that task. */
internal data class NotePreviewRequest(val noteUri: Uri, val todo: Todo? = null)

/** What the preview shows of one note: read fresh from the file, never from the index. */
private data class PreviewContent(
    val title: String,
    val relPath: String?,
    val folder: Uri?,
    val markdown: String?,
    /** Where the wanted task is in [markdown]. */
    val taskOffset: Int? = null,
    /** Where Obsidian should open the note. */
    val anchor: String? = null,
    /** The wanted task when it can stand elsewhere in the note. */
    val movable: PlacedTask? = null,
)

/**
 * The whole note, nicely rendered, in a bottom sheet: images from the vault, wikilinks open the
 * linked note in the same sheet, and a button opens the note in Obsidian. With [todo] the sheet
 * opens at that task and highlights it, and Obsidian opens at the heading above it. With [onPlaced]
 * the task can be put elsewhere in the note; it runs once that is written.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun NotePreviewSheet(
    noteUri: Uri,
    onDismiss: () -> Unit,
    onObsidianMissing: () -> Unit,
    todo: Todo? = null,
    markers: TaskMarkers = TaskMarkers.Default,
    onPlaced: (() -> Unit)? = null,
) {
    val context = LocalContext.current
    val stack = remember(noteUri) { mutableStateListOf(noteUri) }
    val current = stack.last()
    var content by remember { mutableStateOf<PreviewContent?>(null) }
    var placing by remember { mutableStateOf<PlacedTask?>(null) }

    LaunchedEffect(current) {
        content = null
        content = withContext(Dispatchers.IO) { loadPreview(context, current, todo.takeIf { stack.size == 1 }, markers) }
    }

    val defaultHandler = LocalUriHandler.current
    val handler = remember(current, content) {
        object : UriHandler {
            override fun openUri(uri: String) {
                val linked = ObsidianMarkdown.noteOfLink(uri)
                if (linked != null) {
                    val folder = content?.folder ?: return
                    VaultSync.get(context).findNote(folder, linked)?.let { stack.add(it) }
                } else {
                    runCatching { defaultHandler.openUri(uri) }
                }
            }
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    ) {
        Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (stack.size > 1) {
                    IconButton(onClick = { stack.removeAt(stack.lastIndex) }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.cd_navigate_back))
                    }
                }
                Text(
                    text = content?.title.orEmpty(),
                    style = MaterialTheme.typography.titleLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                val shown = content
                if (shown?.relPath != null && shown.folder != null) {
                    TextButton(onClick = {
                        val vault = ObsidianLinks.vaultName(context, shown.folder)
                        val link = shown.anchor?.let { ObsidianLinks.openNoteAtUri(vault, shown.relPath, it) }
                            ?: ObsidianLinks.openNoteUri(vault, shown.relPath + ".md")
                        if (!ObsidianLinks.launch(context, link)) onObsidianMissing()
                    }) {
                        Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null)
                        Text(stringResource(R.string.preview_open_in_obsidian), modifier = Modifier.padding(start = 6.dp))
                    }
                }
            }
            val markdown = content?.markdown
            when {
                content == null -> Box(Modifier.fillMaxWidth().heightIn(min = 200.dp), contentAlignment = Alignment.Center) {
                    TodosianLoadingIndicator()
                }
                markdown == null -> Text(
                    text = stringResource(R.string.preview_unreadable),
                    style = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier.padding(vertical = 24.dp),
                )
                else -> CompositionLocalProvider(LocalUriHandler provides handler) {
                    val movable = content?.movable
                    NoteText(
                        markdown = markdown,
                        taskOffset = content?.taskOffset,
                        onPlace = if (onPlaced != null && movable != null) ({ placing = movable }) else null,
                    )
                }
            }
        }
    }

    val task = placing
    if (task != null && onPlaced != null) {
        PlaceTaskDialog(
            task = task,
            onDismiss = { placing = null },
            onPlaced = {
                placing = null
                onDismiss()
                onPlaced()
            },
        )
    }
}

/** For the text field of a sheet about one task: opens the preview at that task. */
@Composable
internal fun ShowInNoteButton(onClick: () -> Unit) {
    EdgeIconButton(onClick = onClick, selected = false, description = stringResource(R.string.preview_show_in_note)) {
        Icon(Icons.AutoMirrored.Filled.Article, contentDescription = null, modifier = Modifier.size(20.dp))
    }
}

/** The rendered note; it scrolls to the paragraph around [taskOffset], highlights it and offers [onPlace] below. */
@Composable
private fun NoteText(markdown: String, taskOffset: Int?, onPlace: (() -> Unit)?) {
    val scrollState = rememberScrollState()
    var textCoordinates by remember { mutableStateOf<LayoutCoordinates?>(null) }
    var taskTop by remember { mutableStateOf<Int?>(null) }
    val dragged by scrollState.interactionSource.collectIsDraggedAsState()
    var movedByUser by remember { mutableStateOf(false) }
    LaunchedEffect(dragged) { if (dragged) movedByUser = true }
    // Images above the task load later and push it down: follow it until the user scrolls.
    LaunchedEffect(taskTop, scrollState.viewportSize, scrollState.maxValue) {
        val top = taskTop ?: return@LaunchedEffect
        if (!movedByUser) scrollState.scrollTo((top - scrollState.viewportSize / 3).coerceAtLeast(0))
    }
    val highlight = MaterialTheme.colorScheme.secondaryContainer
    val currentOnPlace by rememberUpdatedState(onPlace)
    val canPlace = onPlace != null
    val components = remember(taskOffset, highlight, canPlace) {
        val paragraph: MarkdownComponent = { model ->
            if (taskOffset != null && taskOffset >= model.node.startOffset && taskOffset < model.node.endOffset) {
                Column {
                    Box(
                        modifier = Modifier
                            .onGloballyPositioned { task ->
                                val text = textCoordinates
                                if (text != null && text.isAttached) taskTop = text.localPositionOf(task, Offset.Zero).y.roundToInt()
                            }
                            .fillMaxWidth()
                            .background(highlight, RoundedCornerShape(6.dp))
                            .padding(horizontal = 6.dp, vertical = 2.dp),
                    ) {
                        CurrentComponentsBridge.paragraph(model)
                    }
                    if (canPlace) {
                        OutlinedButton(onClick = { currentOnPlace?.invoke() }, modifier = Modifier.padding(vertical = 4.dp)) {
                            Icon(Icons.Filled.SwapVert, contentDescription = null, modifier = Modifier.size(18.dp))
                            Text(text = stringResource(R.string.place_task_title), modifier = Modifier.padding(start = 8.dp))
                        }
                    }
                }
            } else {
                CurrentComponentsBridge.paragraph(model)
            }
        }
        markdownComponents(
            paragraph = paragraph,
            checkbox = { MarkdownCheckBox(it.content, it.node, it.typography.text) },
        )
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(scrollState)
            .onPlaced { textCoordinates = it }
            .padding(bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Markdown(
            content = markdown,
            imageTransformer = Coil3ImageTransformerImpl,
            components = components,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

private fun loadPreview(context: android.content.Context, uri: Uri, todo: Todo?, markers: TaskMarkers): PreviewContent {
    val info = VaultSync.get(context).noteInfo(uri)
    val title = info?.second?.substringAfterLast('/')
        ?: runCatching { androidx.documentfile.provider.DocumentFile.fromSingleUri(context, uri)?.name?.removeSuffix(".md") }.getOrNull()
        ?: ""
    val text = runCatching {
        context.contentResolver.openInputStream(uri)?.use { it.readBytes().toString(Charsets.UTF_8) }
    }.getOrNull() ?: return PreviewContent(title, info?.second, info?.first, null)
    val folder = info?.first
    val noteDir = info?.second?.substringBeforeLast('/', "").orEmpty()
    // The vault's files are listed only when the note embeds something.
    val files by lazy { folder?.let { runCatching { listVaultFiles(context, it) }.getOrNull() } }
    // The file may have changed since the list was read: find the task again by its text.
    val lines = text.lines()
    val line = todo?.let { wanted ->
        MarkdownParser.parse(lines, markers)
            .filter { it.text == wanted.text }
            .minWithOrNull(compareBy({ it.isDone != wanted.isDone }, { abs(it.lineIndex - wanted.lineIndex) }))
            ?.lineIndex
    }
    val prepared = ObsidianMarkdown.prepareAt(text, line) { link -> files?.find(link, noteDir)?.toString() }
    return PreviewContent(
        title = title,
        relPath = info?.second,
        folder = folder,
        markdown = prepared.markdown,
        taskOffset = prepared.offset,
        anchor = line?.let { ObsidianMarkdown.anchorOf(lines, it) },
        movable = line?.takeIf { NotePlaces(lines, it).taken != null }?.let { PlacedTask(uri, uri, it, lines[it]) },
    )
}
