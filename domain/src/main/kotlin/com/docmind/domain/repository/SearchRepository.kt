package com.docmind.domain.repository

import com.docmind.domain.model.DocumentAnswer
import com.docmind.domain.model.ParsedQuery
import com.docmind.domain.model.SearchFilter
import com.docmind.domain.model.SearchResult

interface SearchRepository {
    suspend fun search(
        query: String,
        filter: SearchFilter = SearchFilter(),
        limit: Int = 30
    ): Pair<ParsedQuery, List<SearchResult>>

    suspend fun answerFromResults(
        query: String,
        parsedQuery: ParsedQuery,
        results: List<SearchResult>
    ): DocumentAnswer

    suspend fun getFilterSuggestions(): SearchFilterSuggestions
}

data class SearchFilterSuggestions(
    val organizations: List<String>,
    val years: List<String>,
    val tags: List<String>
)
