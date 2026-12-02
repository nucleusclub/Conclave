package com.docmind.app.ui.search

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.docmind.domain.model.DocumentAnswer
import com.docmind.domain.model.DocumentType
import com.docmind.domain.model.ParsedQuery
import com.docmind.domain.model.QueryIntent
import com.docmind.domain.model.SearchFilter
import com.docmind.domain.model.SearchResult
import com.docmind.domain.repository.SearchFilterSuggestions
import com.docmind.domain.repository.SearchRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class SearchUiState(
    val query: String = "",
    val filter: SearchFilter = SearchFilter(),
    val parsedQuery: ParsedQuery? = null,
    val results: List<SearchResult> = emptyList(),
    val answer: DocumentAnswer? = null,
    val suggestions: SearchFilterSuggestions = SearchFilterSuggestions(emptyList(), emptyList(), emptyList()),
    val isSearching: Boolean = false,
    val hasSearched: Boolean = false
)

class SearchViewModel(
    private val searchRepository: SearchRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(SearchUiState())
    val uiState: StateFlow<SearchUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            val suggestions = searchRepository.getFilterSuggestions()
            _uiState.update { it.copy(suggestions = suggestions) }
        }
    }

    fun onQueryChange(query: String) {
        _uiState.update { it.copy(query = query) }
    }

    fun setCategoryFilter(type: DocumentType?) {
        _uiState.update { state ->
            val next = if (state.filter.documentType == type) null else type
            state.copy(filter = state.filter.copy(documentType = next))
        }
        executeSearch()
    }

    fun setOrganizationFilter(org: String?) {
        _uiState.update { state ->
            val next = if (state.filter.organization == org) null else org
            state.copy(filter = state.filter.copy(organization = next))
        }
        executeSearch()
    }

    fun setYearFilter(year: String?) {
        _uiState.update { state ->
            val next = if (state.filter.year == year) null else year
            state.copy(filter = state.filter.copy(year = next))
        }
        executeSearch()
    }

    fun applyQuickQuery(queryText: String) {
        _uiState.update { it.copy(query = queryText) }
        executeSearch()
    }

    fun executeSearch() {
        val current = _uiState.value
        viewModelScope.launch {
            _uiState.update { it.copy(isSearching = true, answer = null) }
            val (parsed, hits) = searchRepository.search(
                query = current.query,
                filter = current.filter
            )
            val answer = if (
                hits.isNotEmpty() &&
                (parsed.intent == QueryIntent.SUMMARIZE || parsed.intent == QueryIntent.QUESTION_ANSWERING)
            ) {
                searchRepository.answerFromResults(current.query, parsed, hits)
            } else {
                null
            }
            _uiState.update {
                it.copy(
                    parsedQuery = parsed,
                    results = hits,
                    answer = answer,
                    isSearching = false,
                    hasSearched = true
                )
            }
        }
    }

    fun summarizeCurrentResults() {
        val current = _uiState.value
        val parsed = current.parsedQuery ?: return
        if (current.results.isEmpty()) return
        viewModelScope.launch {
            val answer = searchRepository.answerFromResults(
                query = current.query.ifBlank { "Summarize documents" },
                parsedQuery = parsed.copy(intent = QueryIntent.SUMMARIZE),
                results = current.results
            )
            _uiState.update { it.copy(answer = answer) }
        }
    }

    companion object {
        fun factory(searchRepository: SearchRepository): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T =
                    SearchViewModel(searchRepository) as T
            }
    }
}
