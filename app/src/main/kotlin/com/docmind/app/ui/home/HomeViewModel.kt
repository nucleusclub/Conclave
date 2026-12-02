package com.docmind.app.ui.home

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.docmind.core.background.BackgroundWorkScheduler
import com.docmind.core.background.DocMindPreferences
import com.docmind.domain.model.Document
import com.docmind.domain.repository.DocumentRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class HomeUiState(
    val documents: List<Document> = emptyList(),
    val documentCount: Int = 0,
    val pendingCount: Int = 0,
    val isImporting: Boolean = false,
    val statusMessage: String? = null
)

class HomeViewModel(
    private val repository: DocumentRepository,
    private val workScheduler: BackgroundWorkScheduler,
    private val preferences: DocMindPreferences
) : ViewModel() {

    private val importing = MutableStateFlow(false)
    private val statusMessage = MutableStateFlow<String?>(null)

    val uiState: StateFlow<HomeUiState> = combine(
        repository.observeAllDocuments(),
        repository.observeDocumentCount(),
        repository.observePendingCount(),
        importing,
        statusMessage
    ) { docs, count, pending, isImporting, message ->
        HomeUiState(
            documents = docs,
            documentCount = count,
            pendingCount = pending,
            isImporting = isImporting,
            statusMessage = message
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = HomeUiState()
    )

    fun importPdfs(uris: List<Uri>) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            importing.value = true
            var successCount = 0
            var failureCount = 0
            var lastError: String? = null

            for (uri in uris) {
                val result = repository.enqueuePdfUri(uri.toString())
                if (result.isSuccess) {
                    successCount++
                } else {
                    failureCount++
                    lastError = result.exceptionOrNull()?.message
                }
            }

            if (successCount > 0) {
                workScheduler.enqueueIndexing(requiresBatteryNotLow = preferences.batteryAwareProcessing)
            }

            importing.value = false
            statusMessage.update {
                when {
                    failureCount == 0 && successCount == 1 -> "Queued 1 PDF for background indexing"
                    failureCount == 0 -> "Queued $successCount PDFs for background indexing"
                    successCount == 0 -> lastError ?: "Failed to queue PDF"
                    else -> "Queued $successCount, failed $failureCount"
                }
            }
        }
    }

    fun clearStatusMessage() {
        statusMessage.value = null
    }

    companion object {
        fun factory(
            repository: DocumentRepository,
            workScheduler: BackgroundWorkScheduler,
            preferences: DocMindPreferences
        ): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T =
                    HomeViewModel(repository, workScheduler, preferences) as T
            }
    }
}
