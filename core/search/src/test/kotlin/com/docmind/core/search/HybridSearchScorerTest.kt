package com.docmind.core.search

import com.docmind.domain.model.Document
import com.docmind.domain.model.DocumentType
import com.docmind.domain.model.ParsedQuery
import com.docmind.domain.model.ProcessingStatus
import com.docmind.domain.model.QueryIntent
import com.docmind.domain.model.SearchFilter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class HybridSearchScorerTest {

    private val scorer = HybridSearchScorer()

    private fun doc(
        id: String,
        filename: String,
        title: String,
        type: DocumentType,
        org: String?,
        date: String?,
        text: String
    ) = Document(
        id = id,
        originalFilename = filename,
        originalUri = "content://docs/$id",
        contentHash = "hash_$id",
        fileSizeBytes = 1024L,
        pageCount = 2,
        isScanned = false,
        isEncrypted = false,
        documentType = type,
        categories = listOf(type),
        title = title,
        organization = org,
        documentDate = date,
        description = text.take(80),
        extractedText = text,
        tags = emptyList(),
        processingStatus = ProcessingStatus.COMPLETED,
        errorMessage = null,
        createdAt = 1000L,
        lastIndexedAt = 2000L
    )

    @Test
    fun `deduplicates multiple matching chunks from the same document and ranks best match first`() {
        val infosysDoc = doc(
            id = "doc-infosys",
            filename = "download_12345.pdf",
            title = "Cloud Computing Certificate",
            type = DocumentType.CERTIFICATE,
            org = "Infosys",
            date = "2025-08-15",
            text = "Infosys Springboard Certificate of Completion in Cloud Computing"
        )
        val otherDoc = doc(
            id = "doc-other",
            filename = "notes.pdf",
            title = "Kubernetes Notes",
            type = DocumentType.EDUCATION,
            org = "University",
            date = "2024-03-10",
            text = "Kubernetes pod scheduling and cloud deployment"
        )

        val parsed = ParsedQuery(
            rawQuery = "my Infosys cloud computing certificate",
            intent = QueryIntent.RETRIEVE,
            organization = "Infosys",
            documentType = DocumentType.CERTIFICATE,
            topics = listOf("Cloud Computing"),
            keywords = listOf("infosys", "cloud", "computing", "certificate")
        )

        val keywordHits = listOf(
            KeywordChunkMatch("doc-infosys", pageNumber = 1, snippet = "Infosys Springboard Certificate", rawBm25 = -4.2),
            KeywordChunkMatch("doc-infosys", pageNumber = 2, snippet = "Cloud Computing track", rawBm25 = -2.1),
            KeywordChunkMatch("doc-other", pageNumber = 1, snippet = "cloud deployment", rawBm25 = -1.0)
        )
        val semanticHits = listOf(
            SemanticChunkMatch("doc-infosys", pageNumber = 1, similarity = 0.85),
            SemanticChunkMatch("doc-other", pageNumber = 1, similarity = 0.35)
        )

        val results = scorer.rank(
            documents = listOf(infosysDoc, otherDoc),
            documentTagsById = mapOf(
                "doc-infosys" to listOf("certificates", "infosys", "cloud computing"),
                "doc-other" to listOf("kubernetes")
            ),
            parsedQuery = parsed,
            filter = SearchFilter(),
            keywordHits = keywordHits,
            semanticHits = semanticHits
        )

        assertEquals(2, results.size)
        assertEquals("doc-infosys", results.first().document.id)
        assertEquals(listOf(1, 2), results.first().matchedPages)
        assertTrue(results.first().score > results.last().score)
    }

    @Test
    fun `applies hard metadata filters accurately`() {
        val doc2025 = doc("d1", "a.pdf", "Hackathon 2025", DocumentType.CERTIFICATE, "Google", "2025-02-01", "Hackathon winner")
        val doc2024 = doc("d2", "b.pdf", "Hackathon 2024", DocumentType.CERTIFICATE, "Microsoft", "2024-02-01", "Hackathon winner")

        val results = scorer.rank(
            documents = listOf(doc2025, doc2024),
            documentTagsById = emptyMap(),
            parsedQuery = ParsedQuery(rawQuery = "", intent = QueryIntent.RETRIEVE),
            filter = SearchFilter(year = "2025", documentType = DocumentType.CERTIFICATE),
            keywordHits = emptyList(),
            semanticHits = emptyList()
        )

        assertEquals(1, results.size)
        assertEquals("d1", results.first().document.id)
    }
}
