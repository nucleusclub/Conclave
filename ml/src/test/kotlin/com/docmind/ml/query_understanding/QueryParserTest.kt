package com.docmind.ml.query_understanding

import com.docmind.domain.model.DocumentType
import com.docmind.domain.model.QueryIntent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class QueryParserTest {

    private val parser = QueryParser()

    @Test
    fun `parses infosys cloud computing certificate query`() {
        val parsed = parser.parse("Find my Infosys certificate related to cloud computing")

        assertEquals(QueryIntent.RETRIEVE, parsed.intent)
        assertEquals("Infosys", parsed.organization)
        assertEquals(DocumentType.CERTIFICATE, parsed.documentType)
        assertTrue("Cloud Computing" in parsed.topics)
        assertTrue("infosys" in parsed.keywords)
    }

    @Test
    fun `parses hackathon certificates from 2025 query`() {
        val parsed = parser.parse("Find my hackathon certificates from 2025")

        assertEquals(QueryIntent.RETRIEVE, parsed.intent)
        assertEquals(DocumentType.CERTIFICATE, parsed.documentType)
        assertEquals("2025", parsed.year)
        assertTrue("hackathon" in parsed.keywords)
    }

    @Test
    fun `parses summarize college documents query`() {
        val parsed = parser.parse("Summarize all documents related to my college")

        assertEquals(QueryIntent.SUMMARIZE, parsed.intent)
        assertEquals(DocumentType.EDUCATION, parsed.documentType)
        assertTrue("college" in parsed.keywords)
    }

    @Test
    fun `parses kubernetes learning query`() {
        val parsed = parser.parse("Find the document where I learned Kubernetes")

        assertEquals(QueryIntent.RETRIEVE, parsed.intent)
        assertTrue("Kubernetes" in parsed.topics)
        assertTrue("kubernetes" in parsed.keywords)
    }
}
