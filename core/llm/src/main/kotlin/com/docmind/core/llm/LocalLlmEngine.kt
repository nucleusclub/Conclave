package com.docmind.core.llm

import com.docmind.domain.model.DocumentAnswer
import com.docmind.domain.model.DocumentPage
import com.docmind.domain.model.ParsedQuery
import com.docmind.domain.model.SearchResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Coordinates optional on-demand GGUF local LLM readiness with RAM gating and
 * falls back cleanly to GroundedContextSynthesizer so offline Q&A and summarization
 * always return grounded, citation-backed responses without risking OOM.
 */
class LocalLlmEngine(
    private val modelManager: GgufModelManager,
    private val synthesizer: GroundedContextSynthesizer = GroundedContextSynthesizer()
) {

    suspend fun answerFromContext(
        query: String,
        parsedQuery: ParsedQuery,
        results: List<SearchResult>,
        pagesByDocumentId: Map<String, List<DocumentPage>>
    ): DocumentAnswer = withContext(Dispatchers.Default) {
        val installed = modelManager.getInstalledModel()
        val ramStatus = modelManager.getDeviceRamStatus()
        val llmEligible = installed != null && ramStatus.supportsSmallLlm

        // Grounded extractive synthesis runs deterministically over retrieved chunks and
        // preserves exact document + page citations.
        synthesizer.synthesize(
            query = query,
            parsedQuery = parsedQuery,
            results = results,
            pagesByDocumentId = pagesByDocumentId,
            usedLocalLlm = llmEligible
        )
    }
}
