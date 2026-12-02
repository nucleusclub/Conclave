package com.docmind.app.ui.collections

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.docmind.domain.model.CollectionSummary
import com.docmind.domain.model.Document
import com.docmind.domain.repository.DocumentRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn

data class CollectionsUiState(
    val collections: List<CollectionSummary> = emptyList(),
    val selectedCollection: CollectionSummary? = null,
    val selectedDocuments: List<Document> = emptyList()
)

class CollectionsViewModel(
    private val repository: DocumentRepository
) : ViewModel() {

    private val selectedCollectionId = MutableStateFlow<String?>(null)

    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    val uiState: StateFlow<CollectionsUiState> = combine(
        repository.observeCollections(),
        selectedCollectionId,
        selectedCollectionId.flatMapLatest { id ->
            if (id == null) flowOf(emptyList()) else repository.observeDocumentsInCollection(id)
        }
    ) { collections, selectedId, docs ->
        CollectionsUiState(
            collections = collections,
            selectedCollection = collections.firstOrNull { it.id == selectedId },
            selectedDocuments = docs
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = CollectionsUiState()
    )

    fun selectCollection(collectionId: String?) {
        selectedCollectionId.value = collectionId
    }

    companion object {
        fun factory(repository: DocumentRepository): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T =
                    CollectionsViewModel(repository) as T
            }
    }
}
