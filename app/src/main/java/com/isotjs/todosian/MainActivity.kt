package com.isotjs.todosian

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.remember
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import androidx.core.net.toUri
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.isotjs.todosian.ui.theme.TodosianTheme
import com.isotjs.todosian.ui.components.LocalVaultColors
import com.isotjs.todosian.ui.components.rememberVaults
import com.isotjs.todosian.ui.components.vaultColorsOf
import androidx.compose.runtime.CompositionLocalProvider
import com.isotjs.todosian.data.VaultSettings
import com.isotjs.todosian.data.settings.ThemeMode
import com.isotjs.todosian.utils.SharedText
import kotlinx.coroutines.flow.MutableStateFlow

/**
 * Request to open the add-task flow; [categoryUri] non-null routes straight into that note.
 * [text] pre-fills the new task, e.g. text shared from another app. [quick] opens ⚡ quick capture
 * instead, which puts the task into the vault's quick-capture list.
 */
data class AddTaskRequest(val tick: Long, val categoryUri: String?, val text: String? = null, val quick: Boolean = false)

class MainActivity : ComponentActivity() {

    private val addTaskSignal = MutableStateFlow(AddTaskRequest(0L, null))

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        handleIntent(intent)

        val preferencesManager = (application as TodosianApplication).preferencesManager
        val fileRepository = (application as TodosianApplication).fileRepository
        val appSettingsRepository = (application as TodosianApplication).appSettingsRepository
        val initialAddTaskRequest = addTaskSignal.value
        setContent {
            val settings = appSettingsRepository.settings.collectAsStateWithLifecycle(
                initialValue = remember { appSettingsRepository.current },
            ).value

            val systemDark = isSystemInDarkTheme()
            val darkTheme = when (settings.themeMode) {
                ThemeMode.SYSTEM -> systemDark
                ThemeMode.LIGHT -> false
                ThemeMode.DARK -> true
            }

            TodosianTheme(
                darkTheme = darkTheme,
                dynamicColor = settings.dynamicColorEnabled,
            ) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background,
                ) {
                    val vaults = rememberVaults()
                    CompositionLocalProvider(LocalVaultColors provides remember(vaults) { vaultColorsOf(vaults) }) {
                        TodosianApp(
                            fileRepository = fileRepository,
                            appSettingsRepository = appSettingsRepository,
                            preferencesManager = preferencesManager,
                            addTaskSignal = addTaskSignal,
                            initialAddTaskRequest = initialAddTaskRequest,
                        )
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIntent(intent)
    }

    private fun handleIntent(intent: Intent?) {
        if (intent == null) return
        val sharedText = if (intent.action == Intent.ACTION_SEND && intent.type?.startsWith("text/") == true) {
            SharedText.toTaskText(
                subject = intent.getStringExtra(Intent.EXTRA_SUBJECT),
                text = intent.getCharSequenceExtra(Intent.EXTRA_TEXT)?.toString(),
            )
        } else {
            null
        }
        // Shared text goes to the quick note (the default list), like the widget button.
        val wantsGlobalAdd = intent.getBooleanExtra(EXTRA_OPEN_ADD_TASK, false) || sharedText != null
        val app = application as TodosianApplication
        val fileRepository = app.fileRepository
        val boundCategory = intent.getStringExtra(EXTRA_OPEN_ADD_TASK_CATEGORY)?.takeIf { it.isNotBlank() }?.toUri()
        // A vault with a quick-capture list gets the task there, through ⚡ quick capture.
        val vaultSettings = VaultSettings.get(this)
        val quickVault = vaultSettings.selectedVault() ?: vaultSettings.vaults().firstOrNull { it.isDefault }?.uri
        val quick = wantsGlobalAdd && boundCategory == null && quickVault?.let { vaultSettings.quickListPattern(it) } != null
        val categoryUri = (boundCategory ?: app.preferencesManager.getDefaultAddTaskFileUri()?.takeIf { wantsGlobalAdd && !quick })
            ?.takeIf { fileRepository.isCategoryUri(it) }
            ?.toString()
        if (wantsGlobalAdd || categoryUri != null) {
            addTaskSignal.value = AddTaskRequest(addTaskSignal.value.tick + 1L, categoryUri, sharedText, quick)
            intent.removeExtra(EXTRA_OPEN_ADD_TASK)
            intent.removeExtra(EXTRA_OPEN_ADD_TASK_CATEGORY)
        }
    }

    companion object {
        const val EXTRA_OPEN_ADD_TASK = "open_add_task"
        const val EXTRA_OPEN_ADD_TASK_CATEGORY = "open_add_task_category"
    }
}
