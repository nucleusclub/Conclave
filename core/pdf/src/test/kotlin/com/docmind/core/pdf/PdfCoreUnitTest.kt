package com.docmind.core.pdf

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test
import java.io.ByteArrayInputStream

class PdfCoreUnitTest {

    @Test
    fun `sha256 produces identical hash for identical streams`() {
        val bytes = "Infosys Springboard Certificate - Cloud Computing".toByteArray()
        val hash1 = PdfHasher.sha256(ByteArrayInputStream(bytes))
        val hash2 = PdfHasher.sha256(ByteArrayInputStream(bytes))

        assertEquals(64, hash1.length)
        assertEquals(hash1, hash2)
    }

    @Test
    fun `sha256 produces distinct hash for modified content`() {
        val hash1 = PdfHasher.sha256(ByteArrayInputStream("doc-v1".toByteArray()))
        val hash2 = PdfHasher.sha256(ByteArrayInputStream("doc-v2".toByteArray()))

        assertNotEquals(hash1, hash2)
    }

    @Test
    fun `normalizeText collapses excessive whitespace and line breaks`() {
        val raw = "  Certificate   of   Completion \r\n\r\n\r\n   Infosys    Springboard \t 2025  "
        val normalized = PdfBoxTextExtractor.normalizeText(raw)

        assertEquals("Certificate of Completion\n\nInfosys Springboard 2025", normalized)
    }
}
