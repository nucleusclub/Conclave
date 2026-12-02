package com.docmind.core.ocr

import com.docmind.domain.model.DocumentPage

object OcrDecisionPolicy {
    const val MIN_MEANINGFUL_CHARS_PER_PAGE = 25
    const val DEFAULT_MAX_OCR_PAGES = 30

    fun needsOcr(page: DocumentPage): Boolean {
        return page.charCount < MIN_MEANINGFUL_CHARS_PER_PAGE
    }

    fun selectPagesForOcr(
        pages: List<DocumentPage>,
        ocrEnabled: Boolean,
        maxPages: Int = DEFAULT_MAX_OCR_PAGES
    ): List<DocumentPage> {
        if (!ocrEnabled) return emptyList()
        return pages.filter { needsOcr(it) }.take(maxPages)
    }
}
