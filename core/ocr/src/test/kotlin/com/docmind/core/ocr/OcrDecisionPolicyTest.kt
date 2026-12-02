package com.docmind.core.ocr

import com.docmind.domain.model.DocumentPage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OcrDecisionPolicyTest {

    @Test
    fun `selects only scanned pages with insufficient embedded text`() {
        val pages = listOf(
            DocumentPage(pageNumber = 1, text = "Infosys Springboard Certificate of Completion in Cloud Computing", charCount = 58),
            DocumentPage(pageNumber = 2, text = "   ", charCount = 0),
            DocumentPage(pageNumber = 3, text = "12", charCount = 2)
        )

        assertFalse(OcrDecisionPolicy.needsOcr(pages[0]))
        assertTrue(OcrDecisionPolicy.needsOcr(pages[1]))
        assertTrue(OcrDecisionPolicy.needsOcr(pages[2]))

        val selected = OcrDecisionPolicy.selectPagesForOcr(pages, ocrEnabled = true)
        assertEquals(listOf(2, 3), selected.map { it.pageNumber })
    }

    @Test
    fun `returns empty list when ocr is disabled`() {
        val pages = listOf(DocumentPage(pageNumber = 1, text = "", charCount = 0))
        val selected = OcrDecisionPolicy.selectPagesForOcr(pages, ocrEnabled = false)
        assertTrue(selected.isEmpty())
    }
}
