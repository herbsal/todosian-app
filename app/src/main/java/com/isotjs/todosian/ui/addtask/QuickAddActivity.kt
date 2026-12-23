package com.isotjs.todosian.ui.addtask

import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.core.net.toUri
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.isotjs.todosian.MainActivity
import com.isotjs.todosian.R
import com.isotjs.todosian.TodosianApplication
import com.isotjs.todosian.data.VaultSettings
import com.isotjs.todosian.data.model.Category
import com.isotjs.todosian.data.settings.ThemeMode
import com.isotjs.todosian.ui.components.AddTaskSheet
import com.isotjs.todosian.ui.components.LocalVaultColors
import com.isotjs.todosian.ui.components.rememberVaults
import com.isotjs.todosian.ui.components.vaultColorsOf
import com.isotjs.todosian.ui.theme.TodosianTheme

/**
 * ⚡ Quick capture on its own over whatever is on screen, for the "+" of the widgets: the home
 * screen behind it does not have to load first. Opened again while a draft is open, the draft stays.
 */
class QuickAddActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val app = application as TodosianApplication
        val fileRepository = app.fileRepository
        if (fileRepository.getFolderUri() == null) {
            // Nothing set up yet: the app shows where to choose a folder.
            startActivity(Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            finishAndRemoveTask()
            return
        }
        enableEdgeToEdge()
        val settingsRepository = app.appSettingsRepository
        // A widget that shows a single list has that list chosen.
        val listUri = intent.getStringExtra(MainActivity.EXTRA_OPEN_ADD_TASK_CATEGORY)
            ?.takeIf { it.isNotBlank() }?.toUri()?.takeIf { fileRepository.isCategoryUri(it) }
        val selectedVault = VaultSettings.get(this).selected.value

        setContent {
            val settings by settingsRepository.settings.collectAsStateWithLifecycle(
                initialValue = remember { settingsRepository.current },
            )
            val darkTheme = when (settings.themeMode) {
                ThemeMode.SYSTEM -> isSystemInDarkTheme()
                ThemeMode.LIGHT -> false
                ThemeMode.DARK -> true
            }
            TodosianTheme(darkTheme = darkTheme, dynamicColor = settings.dynamicColorEnabled) {
                val vaults = rememberVaults()
                // From the note index, which takes a moment only; the sheet then opens in its final shape.
                val lists by produceState<List<Category>?>(null) {
                    val markers = settings.toTaskMarkers()
                    value = fileRepository.getIndexedCategories(markers).ifEmpty {
                        fileRepository.getCategories(markers).getOrDefault(emptyList())
                    }
                }
                CompositionLocalProvider(LocalVaultColors provides remember(vaults) { vaultColorsOf(vaults) }) {
                    lists?.let { categories ->
                        AddTaskSheet(
                            quickCapture = true,
                            vault = selectedVault?.takeIf { selected -> listUri == null && vaults.any { it.uri == selected } },
                            initialListUri = listUri,
                            categories = categories,
                            settings = settings,
                            fileRepository = fileRepository,
                            appSettingsRepository = settingsRepository,
                            defaultListUri = remember { app.preferencesManager.getDefaultAddTaskFileUri() },
                            onDismiss = { finishAndRemoveTask() },
                            onSaved = { listName ->
                                toast(getString(R.string.quick_add_saved, listName))
                                finishAndRemoveTask()
                            },
                            onFailed = { toast(getString(R.string.quick_add_failed)) },
                        )
                    }
                }
            }
        }
    }

    private fun toast(text: String) = Toast.makeText(applicationContext, text, Toast.LENGTH_SHORT).show()
}
