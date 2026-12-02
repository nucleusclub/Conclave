package com.docmind.core.llm

import com.docmind.domain.model.DocumentAnswer
import com.docmind.domain.model.DocumentCitation
import com.docmind.domain.model.DocumentPage
import com.docmind.domain.model.ParsedQuery
import com.docmind.domain.model.QueryIntent
import com.docmind.domain.model.SearchResult

/**
 * Grounded synthesizer that constructs summaries and answers strictly from retrieved
 * document chunks and attaches source filename + page citations.
 * Never invents documents or facts outside retrieved passages.
 */
class GroundedContextSynthesizer {

    fun synthesize(
        query: String,
        parsedQuery: ParsedQuery,
        results: List<SearchResult>,
        pagesByDocumentId: Map<String, List<DocumentPage>>,
        usedLocalLlm: Boolean = false
    ): DocumentAnswer {
        if (results.isEmpty()) {
            return DocumentAnswer(
                answerText = "No matching local documents were found for \"$query\".",
                citations = emptyList(),
                usedLocalLlm = false
            )
        }

        val topResults = results.take(5)
        val citations = mutableListOf<DocumentCitation>()
        val summaryBullets = mutableListOf<String>()

        for (hit in topResults) {
            val doc = hit.document
            val pages = pagesByDocumentId[doc.id].orEmpty()
            val targetPageNum = hit.matchedPages.firstOrNull() ?: 1
            val pageText = pages.firstOrNull { it.pageNumber == targetPageNum }?.text
                ?: hit.matchedSnippet
                .ifBlank { doc.description }

            val excerpt = selectBestExcerpt(
                text = pageText,
                keywords = parsedQuery.keywords,
                maxChars = 220
            )

            citations.add(
                DocumentCitation(
                    documentId = doc.id,
                    originalFilename = doc.originalFilename,
                    title = doc.title,
                    pageNumber = targetPageNum,
                    excerpt = excerpt
                )
            )

            val meta = listOfNotNull(
                doc.organization,
                doc.documentDate,
                doc.documentType.displayName
            ).joinToString(", ")

            val line = if (parsedQuery.intent == QueryIntent.SUMMARIZE) {
                "• ${doc.title} ($meta): $excerpt [${doc.originalFilename}, p.$targetPageNum]"
            } else {
                "• From ${doc.title} (${doc.originalFilename}, p.$targetPageNum): $excerpt"
            }
            summaryBullets.add(line)
        }

        val header = when (parsedQuery.intent) {
            QueryIntent.SUMMARIZE -> "Summary across ${topResults.size} matching document(s):"
            QueryIntent.QUESTION_ANSWERING -> "Answer grounded in ${topResults.size} local document(s):"
            QueryIntent.RETRIEVE -> "Top ${topResults.size} matching document(s):"
        }

        return DocumentAnswer(
            answerText = "$header\n\n${summaryBullets.joinToString("\n")}",
            citations = citations,
            usedLocalLlm = usedLocalLlm
        )
    }

    internal fun selectBestExcerpt(text: String, keywords: List<String>, maxChars: Int): String {
        val sentences = text.split(Regex("(?<=[.!?\\n])\\s+"))
            .map { it.trim() }
            .filter { it.isNotEmpty() }

        if (sentences.isEmpty()) return text.take(maxChars)
        if (keywords.isEmpty()) return sentences.take(2).joinToString(" ").take(maxChars)

        val scored = sentences.map { sentence ->
            val lower = sentence.lowercase()
            val hits = keywords.count { lower.contains(it) }
            sentence to hits
        }
        val best = scored.maxByOrNull { it.second }?.first ?: sentences.first()
        return best.take(maxChars)
    }
}
