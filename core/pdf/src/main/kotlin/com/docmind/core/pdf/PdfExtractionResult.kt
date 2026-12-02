package com.docmind.core.pdf

import com.docmind.domain.model.DocumentPage

data class PdfMetadata(
    val title: String?,
    val author: String?,
    val subject: String?,
    val creator: String?,
    val keywords: String?
)

sealed class PdfExtractionResult {
    data class Success(
        val metadata: PdfMetadata,
        val pages: List<DocumentPage>,
        val pageCount: Int,
        val isScanned: Boolean
    ) : PdfExtractionResult()

    data class Encrypted(val message: String) : PdfExtractionResult()
    data class Corrupted(val message: String) : PdfExtractionResult()
}
