package com.docmind.data

import com.docmind.core.database.entity.DocumentChunkEntity
import com.docmind.data.mapper.toDomain
import com.docmind.data.mapper.toDomainPage
import com.docmind.data.mapper.toEntity
import com.docmind.data.repository.DocumentRepositoryImpl
import com.docmind.domain.model.Document
import com.docmind.domain.model.DocumentType
import com.docmind.domain.model.ProcessingStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DocumentRepositoryUnitTest {

    @Test
    fun `isSupportedPdf accepts pdf mime or extension and rejects others`() {
        assertTrue(DocumentRepositoryImpl.isSupportedPdf("application/pdf", "file"))
        assertTrue(DocumentRepositoryImpl.isSupportedPdf(null, "download_12345.pdf"))
        assertTrue(DocumentRepositoryImpl.isSupportedPdf("application/octet-stream", "CERT.PDF"))
        assertFalse(DocumentRepositoryImpl.isSupportedPdf("image/png", "photo.png"))
        assertFalse(DocumentRepositoryImpl.isSupportedPdf("text/plain", "notes.txt"))
    }

    @Test
    fun `buildDescription handles scanned and text documents`() {
        val scannedDesc = DocumentRepositoryImpl.buildDescription(pageCount = 2, isScanned = true, text = "   ")
        assertTrue(scannedDesc.contains("Scanned PDF"))
        assertTrue(scannedDesc.contains("2 pages"))

        val textDesc = DocumentRepositoryImpl.buildDescription(
            pageCount = 1,
            isScanned = false,
            text = "Infosys Springboard\nCertificate of Completion\nCloud Computing"
        )
        assertEquals("Infosys Springboard Certificate of Completion Cloud Computing", textDesc)
    }

    @Test
    fun `document mapper round-trips domain and database entities`() {
        val doc = Document(
            id = "doc-1",
            originalFilename = "download_12345.pdf",
            originalUri = "content://downloads/12345",
            contentHash = "abc123",
            fileSizeBytes = 20480L,
            pageCount = 1,
            isScanned = false,
            isEncrypted = false,
            documentType = DocumentType.CERTIFICATE,
            title = "Cloud Computing Certificate",
            organization = "Infosys",
            documentDate = "2025-05-10",
            description = "Infosys certificate",
            extractedText = "Awarded for Cloud Computing",
            processingStatus = ProcessingStatus.COMPLETED,
            errorMessage = null,
            createdAt = 1000L,
            lastIndexedAt = 2000L
        )

        val roundTripped = doc.toEntity().toDomain()
        assertEquals(doc, roundTripped)

        val chunk = DocumentChunkEntity(
            id = "doc-1_p1",
            documentId = "doc-1",
            pageNumber = 1,
            chunkIndex = 0,
            content = "Awarded for Cloud Computing",
            charCount = 25
        )
        val page = chunk.toDomainPage()
        assertEquals(1, page.pageNumber)
        assertEquals("Awarded for Cloud Computing", page.text)
        assertEquals(25, page.charCount)
    }
}
