package com.docmind.core.llm

import com.docmind.domain.model.Document
import com.docmind.domain.model.DocumentPage
import com.docmind.domain.model.DocumentType
import com.docmind.domain.model.ParsedQuery
import com.docmind.domain.model.ProcessingStatus
import com.docmind.domain.model.QueryIntent
import com.docmind.domain.model.SearchResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GroundedContextSynthesizerTest {

    private val synthesizer = GroundedContextSynthesizer()

    @Test
    fun `synthesizes grounded multi-document summary with accurate citations`() {
        val doc1 = Document(
            id = "d1",
            originalFilename = "college_transcript_sem6.pdf",
            originalUri = "content://docs/d1",
            contentHash = "h1",
            fileSizeBytes = 1000L,
            pageCount = 2,
            isScanned = false,
            isEncrypted = false,
            documentType = DocumentType.EDUCATION,
            title = "Semester 6 Transcript",
            organization = "VTU University",
            documentDate = "2025-06-20",
            description = "Semester 6 grades",
            extractedText = "",
            processingStatus = ProcessingStatus.COMPLETED,
            errorMessage = null,
            createdAt = 1000L,
            lastIndexedAt = 2000L
        )
        val result1 = SearchResult(
            document = doc1,
            score = 0.9,
            keywordScore = 0.8,
            metadataScore = 1.0,
            semanticScore = 0.7,
            matchedSnippet = "CGPA 9.12",
            matchedPages = listOf(2)
        )
        val pages = mapOf(
            "d1" to listOf(
                DocumentPage(1, "Student Info", 12),
                DocumentPage(2, "College Semester 6 Result: CGPA 9.12 in Computer Science.", 57)
            )
        )

        val answer = synthesizer.synthesize(
            query = "Summarize all documents related to my college",
            parsedQuery = ParsedQuery(
                rawQuery = "Summarize all documents related to my college",
                intent = QueryIntent.SUMMARIZE,
                documentType = DocumentType.EDUCATION,
                keywords = listOf("college")
            ),
            results = listOf(result1),
            pagesByDocumentId = pages
        )

        assertEquals(1, answer.citations.size)
        assertEquals("college_transcript_sem6.pdf", answer.citations.first().originalFilename)
        assertEquals(2, answer.citations.first().pageNumber)
        assertTrue(answer.answerText.contains("CGPA 9.12"))
        assertTrue(answer.answerText.contains("p.2"))
    }

    @Test
    fun `does not invent documents when search results are empty`() {
        val answer = synthesizer.synthesize(
            query = "What is my passport number?",
            parsedQuery = ParsedQuery(rawQuery = "What is my passport number?", intent = QueryIntent.QUESTION_ANSWERING),
            results = emptyList(),
            pagesByDocumentId = emptyMap()
        )

        assertTrue(answer.citations.isEmpty())
        assertTrue(answer.answerText.contains("No matching local documents"))
    }

    @Test
    fun `validates gguf magic header bytes`() {
        assertTrue(GgufModelManager.isValidGgufHeader(byteArrayOf('G'.code.toByte(), 'G'.code.toByte(), 'U'.code.toByte(), 'F'.code.toByte(), 3)))
        assertFalse(GgufModelManager.isValidGgufHeader(byteArrayOf('P'.code.toByte(), 'K'.code.toByte(), 3, 4)))
    }
}
