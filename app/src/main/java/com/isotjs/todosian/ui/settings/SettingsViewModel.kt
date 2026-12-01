package com.isotjs.todosian.ui.settings

import android.net.Uri
import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.isotjs.todosian.R
import com.isotjs.todosian.data.FileRepository
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class ExtraFolderUiState(
    val uri: Uri,
    val displayName: String,
    val hasPersistedPermission: Boolean,
)

data class StorageUiState(
    val folderUri: Uri? = null,
    val extraFolders: List<ExtraFolderUiState> = emptyList(),
    val folderDisplayName: String? = null,
    val hasPersistedPermission: Boolean = false,
    val markdownFileCount: Int? = null,
    val isChecking: Boolean = false,
)

class SettingsViewModel(
    private val fileRepository: FileRepository,
) : ViewModel() {
    private val _storageState = MutableStateFlow(StorageUiState(isChecking = true))
    val storageState: StateFlow<StorageUiState> = _storageState.asStateFlow()

    private val _events = MutableSharedFlow<Event>()
    val events = _events.asSharedFlow()

    init {
        refreshStorageStatus()
    }

    fun refreshStorageStatus() {
        viewModelScope.launch {
            val current = fileRepository.getFolderUri()
            if (current == null) {
                _storageState.value = StorageUiState(
                    folderUri = null,
                    folderDisplayName = null,
                    hasPersistedPermission = false,
                    markdownFileCount = null,
                    isChecking = false,
                )
                return@launch
            }

            val folderName = fileRepository.getFolderDisplayName(current).getOrNull()
            val extraFolders = fileRepository.getExtraFolderUris().map { uri ->
                ExtraFolderUiState(
                    uri = uri,
                    displayName = fileRepository.getFolderDisplayName(uri).getOrNull() ?: uri.toString(),
                    hasPersistedPermission = fileRepository.hasPersistedReadWritePermission(uri),
                )
            }
            _storageState.value = _storageState.value.copy(
                folderUri = current,
                extraFolders = extraFolders,
                folderDisplayName = folderName,
                hasPersistedPermission = fileRepository.hasPersistedReadWritePermission(current),
                isChecking = true,
            )

            val count = fileRepository.countMarkdownFiles(current)
            _storageState.value = _storageState.value.copy(
                markdownFileCount = count.getOrNull(),
                isChecking = false,
            )
        }
    }

    fun addExtraFolder(uri: Uri) {
        viewModelScope.launch {
            if (uri == fileRepository.getFolderUri() || uri in fileRepository.getExtraFolderUris()) {
                _events.emit(Event.ShowMessage(R.string.settings_extra_folder_already_added))
                return@launch
            }
            val added = fileRepository.addExtraFolder(uri)
            if (added.isFailure) {
                _events.emit(Event.ShowMessage(R.string.error_folder_invalid))
                return@launch
            }
            _events.emit(Event.ShowMessage(R.string.vault_added))
            refreshStorageStatus()
        }
    }

    fun setDefaultVault(uri: Uri) {
        viewModelScope.launch {
            fileRepository.setDefaultVault(uri)
            refreshStorageStatus()
        }
    }

    /** Removing the default vault makes the next one the default first. The files stay where they are. */
    fun removeVault(uri: Uri) {
        viewModelScope.launch {
            if (uri == fileRepository.getFolderUri()) {
                val next = fileRepository.getExtraFolderUris().firstOrNull() ?: return@launch
                if (fileRepository.setDefaultVault(next).isFailure) return@launch
            }
            fileRepository.removeExtraFolder(uri)
            refreshStorageStatus()
        }
    }

    fun resetFolder() {
        viewModelScope.launch {
            fileRepository.clearFolderUri()
            _events.emit(Event.RequireOnboarding)
        }
    }

    sealed interface Event {
        data class ShowMessage(@param:StringRes val messageResId: Int) : Event
        data object RequireOnboarding : Event
    }
}
