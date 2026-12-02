package com.docmind.app.ui.details

import android.graphics.Bitmap
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.docmind.core.pdf.PdfPageRenderer
import com.docmind.domain.model.Document
import com.docmind.domain.model.DocumentPage
import com.docmind.domain.model.ExtractedEntity
import com.docmind.domain.repository.DocumentRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class DocumentDetailsUiState(
    val document: Document? = null,
    val pages: List<DocumentPage> = emptyList(),
    val entities: List<ExtractedEntity> = emptyList(),
    val tags: List<String> = emptyList(),
    val previewBitmap: Bitmap? = null,
    val isLoadingPreview: Boolean = false,
    val isDeleted: Boolean = false
)

class DocumentDetailsViewModel(
    private val documentId: String,
    private val repository: DocumentRepository,
    private val pageRenderer: PdfPageRenderer
) : ViewModel() {

    private val _uiState = MutableStateFlow(DocumentDetailsUiState())
    val uiState: StateFlow<DocumentDetailsUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            repository.observeDocumentById(documentId).collect { doc ->
                _uiState.update { it.copy(document = doc) }
                if (doc != null) {
                    loadPagesAndPreview(doc)
                }
            }
        }
    }

    private suspend fun loadPagesAndPreview(doc: Document) {
        val pages = repository.getDocumentPages(doc.id)
        val entities = repository.getDocumentEntities(doc.id)
        val tags = repository.getDocumentTags(doc.id)
        _uiState.update { it.copy(pages = pages, entities = entities, tags = tags) }

        if (_uiState.value.previewBitmap == null && !doc.isEncrypted && doc.pageCount > 0) {
            _uiState.update { it.copy(isLoadingPreview = true) }
            val bitmap = runCatching {
                pageRenderer.renderPagePreview(Uri.parse(doc.originalUri), pageIndex = 0)
            }.getOrNull()
            _uiState.update { it.copy(previewBitmap = bitmap, isLoadingPreview = false) }
        }
    }

    fun deleteDocumentIndex() {
        viewModelScope.launch {
            repository.deleteDocumentIndex(documentId)
            _uiState.update { it.copy(isDeleted = true) }
        }
    }

    override fun onCleared() {
        super.onCleared()
        _uiState.value.previewBitmap?.recycle()
    }

    companion object {
        fun factory(
            documentId: String,
            repository: DocumentRepository,
            pageRenderer: PdfPageRenderer
        ): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T =
                DocumentDetailsViewModel(documentId, repository, pageRenderer) as T
        }
    }
}
