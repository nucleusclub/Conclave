package com.docmind.domain.model

enum class QueryIntent {
    RETRIEVE,
    SUMMARIZE,
    QUESTION_ANSWERING
}

data class SearchFilter(
    val organization: String? = null,
    val documentType: DocumentType? = null,
    val year: String? = null,
    val tag: String? = null
)

data class ParsedQuery(
    val rawQuery: String,
    val intent: QueryIntent,
    val organization: String? = null,
    val documentType: DocumentType? = null,
    val year: String? = null,
    val topics: List<String> = emptyList(),
    val keywords: List<String> = emptyList()
)

data class SearchResult(
    val document: Document,
    val score: Double,
    val keywordScore: Double,
    val metadataScore: Double,
    val semanticScore: Double,
    val matchedSnippet: String,
    val matchedPages: List<Int>
)

data class DocumentCitation(
    val documentId: String,
    val originalFilename: String,
    val title: String,
    val pageNumber: Int,
    val excerpt: String
)

data class DocumentAnswer(
    val answerText: String,
    val citations: List<DocumentCitation>,
    val usedLocalLlm: Boolean
)
