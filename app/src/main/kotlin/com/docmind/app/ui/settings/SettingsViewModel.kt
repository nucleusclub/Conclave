package com.docmind.app.ui.settings

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.docmind.core.background.BackgroundWorkScheduler
import com.docmind.core.background.DocMindPreferences
import com.docmind.core.embeddings.EmbeddingEngine
import com.docmind.core.llm.GgufModelManager
import com.docmind.domain.repository.DocumentRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class SettingsUiState(
    val indexedCount: Int = 0,
    val pendingCount: Int = 0,
    val totalIndexedFileBytes: Long = 0L,
    val databaseSizeBytes: Long = 0L,
    val ocrEnabled: Boolean = true,
    val batteryAwareProcessing: Boolean = true,
    val semanticSearchEnabled: Boolean = true,
    val watchedFolderUri: String? = null,
    val embeddingModelId: String = "local-ngram-128",
    val onnxModelAvailable: Boolean = false,
    val ggufModelName: String? = null,
    val ggufModelSizeBytes: Long = 0L,
    val deviceSupportsSmallLlm: Boolean = false,
    val modelStatusMessage: String? = null
)

class SettingsViewModel(
    private val context: Context,
    private val repository: DocumentRepository,
    private val preferences: DocMindPreferences,
    private val workScheduler: BackgroundWorkScheduler,
    private val embeddingEngine: EmbeddingEngine,
    private val ggufModelManager: GgufModelManager
) : ViewModel() {

    private val prefsTick = MutableStateFlow(0)
    private val modelStatusMessage = MutableStateFlow<String?>(null)

    val uiState: StateFlow<SettingsUiState> = combine(
        repository.observeAllDocuments(),
        repository.observeDocumentCount(),
        repository.observePendingCount(),
        prefsTick,
        modelStatusMessage
    ) { docs, indexed, pending, _, modelMsg ->
        val dbFile = context.getDatabasePath("docmind.db")
        val dbBytes = if (dbFile.exists()) dbFile.length() else 0L
        val gguf = ggufModelManager.getInstalledModel()
        val ramStatus = ggufModelManager.getDeviceRamStatus()
        SettingsUiState(
            indexedCount = indexed,
            pendingCount = pending,
            totalIndexedFileBytes = docs.sumOf { it.fileSizeBytes },
            databaseSizeBytes = dbBytes,
            ocrEnabled = preferences.ocrEnabled,
            batteryAwareProcessing = preferences.batteryAwareProcessing,
            semanticSearchEnabled = preferences.semanticSearchEnabled,
            watchedFolderUri = preferences.watchedFolderUri,
            embeddingModelId = embeddingEngine.modelId,
            onnxModelAvailable = embeddingEngine.isOnnxModelAvailable(),
            ggufModelName = gguf?.name,
            ggufModelSizeBytes = gguf?.sizeBytes ?: 0L,
            deviceSupportsSmallLlm = ramStatus.supportsSmallLlm,
            modelStatusMessage = modelMsg
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = SettingsUiState()
    )

    fun setOcrEnabled(enabled: Boolean) {
        preferences.ocrEnabled = enabled
        prefsTick.value++
    }

    fun setBatteryAwareProcessing(enabled: Boolean) {
        preferences.batteryAwareProcessing = enabled
        prefsTick.value++
    }

    fun setSemanticSearchEnabled(enabled: Boolean) {
        preferences.semanticSearchEnabled = enabled
        prefsTick.value++
    }

    fun setWatchedFolder(uri: Uri) {
        runCatching {
            context.contentResolver.takePersistableUriPermission(
                uri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION
            )
        }
        preferences.watchedFolderUri = uri.toString()
        prefsTick.value++
        workScheduler.schedulePeriodicFolderScan(preferences.batteryAwareProcessing)
        workScheduler.enqueueFolderScan()
    }

    fun scanWatchedFolderNow() {
        workScheduler.enqueueFolderScan()
    }

    fun reindexAllDocuments() {
        viewModelScope.launch {
            repository.markAllForReindex()
            workScheduler.enqueueIndexing(requiresBatteryNotLow = false)
        }
    }

    fun retryFailedDocuments() {
        viewModelScope.launch {
            repository.retryFailedDocuments()
            workScheduler.enqueueIndexing(requiresBatteryNotLow = false)
        }
    }

    fun clearAllIndexedData() {
        viewModelScope.launch {
            repository.clearAllIndexedData()
        }
    }

    fun importGgufModel(uri: Uri) {
        viewModelScope.launch {
            val result = ggufModelManager.importGgufModel(uri)
            modelStatusMessage.value = if (result.isSuccess) {
                "Imported ${result.getOrNull()?.name}"
            } else {
                result.exceptionOrNull()?.message ?: "Failed to import GGUF model"
            }
            prefsTick.value++
        }
    }

    fun removeGgufModel() {
        ggufModelManager.removeInstalledModel()
        modelStatusMessage.value = "Removed local GGUF model"
        prefsTick.value++
    }

    companion object {
        fun factory(
            context: Context,
            repository: DocumentRepository,
            preferences: DocMindPreferences,
            workScheduler: BackgroundWorkScheduler,
            embeddingEngine: EmbeddingEngine,
            ggufModelManager: GgufModelManager
        ): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T =
                    SettingsViewModel(
                        context.applicationContext,
                        repository,
                        preferences,
                        workScheduler,
                        embeddingEngine,
                        ggufModelManager
                    ) as T
            }
    }
}
