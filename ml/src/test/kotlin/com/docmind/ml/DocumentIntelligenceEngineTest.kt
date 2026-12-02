package com.docmind.ml

import com.docmind.domain.model.DocumentPage
import com.docmind.domain.model.DocumentType
import com.docmind.domain.model.EntityType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DocumentIntelligenceEngineTest {

    private val engine = DocumentIntelligenceEngine()

    @Test
    fun `infosys cloud computing certificate with generic filename is accurately analyzed`() {
        val pages = listOf(
            DocumentPage(
                pageNumber = 1,
                text = """
                    Infosys Springboard
                    Certificate of Completion
                    This is to certify that Priya Sharma has successfully completed the course
                    Cloud Computing Fundamentals
                    Credential ID: INF-CC-2025-98712
                    Issued on: August 15, 2025
                """.trimIndent(),
                charCount = 180
            )
        )

        val result = engine.analyze(
            filename = "download_12345.pdf",
            metadataTitle = null,
            metadataAuthor = null,
            pages = pages,
            isScanned = false
        )

        assertEquals(DocumentType.CERTIFICATE, result.primaryType)
        assertTrue(DocumentType.CERTIFICATE in result.categories)
        assertEquals("Infosys", result.primaryOrganization)
        assertEquals("2025-08-15", result.primaryDate)
        assertTrue(result.entities.any { it.type == EntityType.TOPIC && it.value == "Cloud Computing" })
        assertTrue(result.entities.any { it.type == EntityType.PERSON && it.value == "Priya Sharma" })
        assertTrue(result.entities.any { it.type == EntityType.IDENTIFIER && it.value == "INF-CC-2025-98712" })
        assertTrue("Certificates" in result.collections)
        assertTrue("Infosys" in result.collections)
        assertTrue("cloud computing" in result.tags)
    }

    @Test
    fun `misleading filename does not override content classification`() {
        val pages = listOf(
            DocumentPage(
                pageNumber = 1,
                text = """
                    Offer of Internship
                    Company: Accenture
                    We are pleased to offer you a Summer Intern position with a monthly stipend.
                    Joining Date: 01/06/2025
                """.trimIndent(),
                charCount = 150
            )
        )

        val result = engine.analyze(
            filename = "IMG_20250601_receipt.pdf",
            metadataTitle = null,
            metadataAuthor = null,
            pages = pages,
            isScanned = false
        )

        assertEquals(DocumentType.INTERNSHIP, result.primaryType)
        assertEquals("Accenture", result.primaryOrganization)
        assertEquals("2025-06-01", result.primaryDate)
    }

    @Test
    fun `extracts multiple organizations and multi-label categories`() {
        val pages = listOf(
            DocumentPage(
                pageNumber = 1,
                text = """
                    Certificate of Internship Completion
                    Offered by Google Cloud in partnership with Coursera.
                    Successfully completed Kubernetes and Docker microservices training.
                    Registration No: REG2025CS104
                    Date: 2025-07-20
                """.trimIndent(),
                charCount = 210
            )
        )

        val result = engine.analyze(
            filename = "doc_99.pdf",
            metadataTitle = null,
            metadataAuthor = null,
            pages = pages,
            isScanned = false
        )

        val orgs = result.entities.filter { it.type == EntityType.ORGANIZATION }.map { it.value }
        assertTrue("Google Cloud" in orgs)
        assertTrue("Coursera" in orgs)
        assertTrue(DocumentType.CERTIFICATE in result.categories)
        assertTrue(DocumentType.INTERNSHIP in result.categories)
        assertTrue(result.entities.any { it.type == EntityType.IDENTIFIER && it.value == "REG2025CS104" })
        assertTrue(result.entities.any { it.type == EntityType.SKILL && it.value == "Kubernetes" })
        assertTrue("Technical Documents" in result.collections)
    }

    @Test
    fun `parses dates in multiple formats`() {
        val pages = listOf(
            DocumentPage(
                pageNumber = 1,
                text = """
                    Issued: 15th August 2025
                    Valid from 2025-01-10 to 31/12/2025
                    Exam session: May 2025
                """.trimIndent(),
                charCount = 90
            )
        )

        val result = engine.analyze(
            filename = "dates_test.pdf",
            metadataTitle = null,
            metadataAuthor = null,
            pages = pages,
            isScanned = false
        )

        val dates = result.entities.filter { it.type == EntityType.DATE }.map { it.value }
        assertTrue("2025-08-15" in dates)
        assertTrue("2025-01-10" in dates)
        assertTrue("2025-12-31" in dates)
        assertTrue("2025-05" in dates)
    }
}
