package com.docmind.core.search

import com.docmind.domain.model.Document
import com.docmind.domain.model.ParsedQuery
import com.docmind.domain.model.SearchFilter
import com.docmind.domain.model.SearchResult
import kotlin.math.abs

data class HybridSearchWeights(
    val keywordWeight: Double = 0.45,
    val metadataWeight: Double = 0.35,
    val semanticWeight: Double = 0.20
)

data class KeywordChunkMatch(
    val documentId: String,
    val pageNumber: Int,
    val snippet: String,
    val rawBm25: Double
)

data class SemanticChunkMatch(
    val documentId: String,
    val pageNumber: Int,
    val similarity: Double
)

class HybridSearchScorer(
    private val weights: HybridSearchWeights = HybridSearchWeights()
) {

    fun buildFtsQuery(keywords: List<String>): String {
        val sanitized = keywords
            .map { it.replace(Regex("[^a-zA-Z0-9]"), "").trim() }
            .filter { it.length >= 2 }
            .distinct()
        if (sanitized.isEmpty()) return ""
        return sanitized.joinToString(" OR ") { "${it}*" }
    }

    fun rank(
        documents: List<Document>,
        documentTagsById: Map<String, List<String>>,
        parsedQuery: ParsedQuery,
        filter: SearchFilter,
        keywordHits: List<KeywordChunkMatch>,
        semanticHits: List<SemanticChunkMatch>,
        limit: Int = 30
    ): List<SearchResult> {
        val filteredDocs = documents.filter { doc ->
            matchesHardFilter(doc, documentTagsById[doc.id].orEmpty(), filter)
        }
        if (filteredDocs.isEmpty()) return emptyList()

        val docById = filteredDocs.associateBy { it.id }

        // Normalize FTS5 BM25 scores per document (BM25 in SQLite is negative: more negative = better)
        val keywordByDoc = keywordHits
            .filter { it.documentId in docById }
            .groupBy { it.documentId }

        val maxAbsBm25 = keywordHits.maxOfOrNull { abs(it.rawBm25) }?.coerceAtLeast(1.0) ?: 1.0

        val semanticByDoc = semanticHits
            .filter { it.documentId in docById }
            .groupBy { it.documentId }

        val results = mutableListOf<SearchResult>()

        for (doc in filteredDocs) {
            val tags = documentTagsById[doc.id].orEmpty()
            val docKeywords = keywordByDoc[doc.id].orEmpty()
            val docSemantics = semanticByDoc[doc.id].orEmpty()

            val keywordScore = if (docKeywords.isNotEmpty()) {
                val best = docKeywords.minByOrNull { it.rawBm25 }!!
                (abs(best.rawBm25) / maxAbsBm25).coerceIn(0.15, 1.0)
            } else {
                fallbackKeywordOverlap(doc, parsedQuery.keywords)
            }

            val metadataScore = computeMetadataScore(doc, tags, parsedQuery, filter)
            val semanticScore = docSemantics.maxOfOrNull { it.similarity.coerceIn(0.0, 1.0) } ?: 0.0

            val hasQuery = parsedQuery.rawQuery.isNotBlank()
            val totalScore = if (!hasQuery) {
                if (metadataScore > 0.0) metadataScore else 0.5
            } else {
                (keywordScore * weights.keywordWeight) +
                    (metadataScore * weights.metadataWeight) +
                    (semanticScore * weights.semanticWeight)
            }

            // Exclude completely irrelevant documents when a query is active
            if (hasQuery && keywordScore <= 0.0 && metadataScore <= 0.0 && semanticScore < 0.25) {
                continue
            }

            val bestSnippet = docKeywords.minByOrNull { it.rawBm25 }?.snippet
                ?.takeIf { it.isNotBlank() }
                ?: doc.description

            val matchedPages = (docKeywords.map { it.pageNumber } + docSemantics.filter { it.similarity >= 0.25 }.map { it.pageNumber })
                .filter { it > 0 }
                .distinct()
                .sorted()

            results.add(
                SearchResult(
                    document = doc,
                    score = totalScore,
                    keywordScore = keywordScore,
                    metadataScore = metadataScore,
                    semanticScore = semanticScore,
                    matchedSnippet = bestSnippet,
                    matchedPages = matchedPages
                )
            )
        }

        return results
            .sortedByDescending { it.score }
            .take(limit)
    }

    private fun matchesHardFilter(doc: Document, tags: List<String>, filter: SearchFilter): Boolean {
        filter.organization?.let { org ->
            if (!doc.organization.equals(org, ignoreCase = true) &&
                !doc.extractedText.contains(org, ignoreCase = true)
            ) {
                return false
            }
        }
        filter.documentType?.let { type ->
            if (type !in doc.categories && doc.documentType != type) {
                return false
            }
        }
        filter.year?.let { year ->
            val dateMatches = doc.documentDate?.startsWith(year) == true
            val textMatches = doc.extractedText.contains(year)
            if (!dateMatches && !textMatches) return false
        }
        filter.tag?.let { tag ->
            if (tags.none { it.equals(tag, ignoreCase = true) }) return false
        }
        return true
    }

    private fun computeMetadataScore(
        doc: Document,
        tags: List<String>,
        parsedQuery: ParsedQuery,
        filter: SearchFilter
    ): Double {
        var signals = 0
        var matched = 0.0

        val targetOrg = filter.organization ?: parsedQuery.organization
        if (targetOrg != null) {
            signals++
            if (doc.organization?.contains(targetOrg, ignoreCase = true) == true) {
                matched += 1.0
            } else if (tags.any { it.contains(targetOrg, ignoreCase = true) }) {
                matched += 0.8
            }
        }

        val targetType = filter.documentType ?: parsedQuery.documentType
        if (targetType != null) {
            signals++
            if (targetType in doc.categories || doc.documentType == targetType) {
                matched += 1.0
            }
        }

        val targetYear = filter.year ?: parsedQuery.year
        if (targetYear != null) {
            signals++
            if (doc.documentDate?.startsWith(targetYear) == true) {
                matched += 1.0
            } else if (doc.extractedText.contains(targetYear)) {
                matched += 0.6
            }
        }

        if (parsedQuery.topics.isNotEmpty()) {
            signals++
            val topicHits = parsedQuery.topics.count { topic ->
                tags.any { it.equals(topic, ignoreCase = true) } ||
                    doc.extractedText.contains(topic, ignoreCase = true)
            }
            if (topicHits > 0) {
                matched += (topicHits.toDouble() / parsedQuery.topics.size).coerceAtMost(1.0)
            }
        }

        return if (signals == 0) 0.0 else (matched / signals).coerceIn(0.0, 1.0)
    }

    private fun fallbackKeywordOverlap(doc: Document, keywords: List<String>): Double {
        if (keywords.isEmpty()) return 0.0
        val haystack = "${doc.title} ${doc.originalFilename} ${doc.organization.orEmpty()} ${doc.extractedText}".lowercase()
        val hits = keywords.count { haystack.contains(it) }
        return (hits.toDouble() / keywords.size).coerceIn(0.0, 1.0)
    }
}
