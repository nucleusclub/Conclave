package com.docmind.domain.model

/**
 * Lifecycle state of a document in the local indexing pipeline.
 */
enum class ProcessingStatus {
    PENDING,
    PROCESSING,
    COMPLETED,
    FAILED
}

/**
 * Document classification categories. A document can belong to multiple categories.
 */
enum class DocumentType(val displayName: String) {
    CERTIFICATE("Certificates"),
    EDUCATION("Education"),
    IDENTITY("Identity"),
    FINANCE("Finance"),
    EMPLOYMENT("Employment"),
    INTERNSHIP("Internships"),
    LEGAL("Legal"),
    MEDICAL("Medical"),
    RECEIPT("Receipts"),
    PERSONAL("Personal"),
    OTHER("Other")
}

/**
 * Semantic entity types extracted from document content and metadata.
 */
enum class EntityType {
    ORGANIZATION,
    PERSON,
    DATE,
    TOPIC,
    SKILL,
    IDENTIFIER
}

data class ExtractedEntity(
    val type: EntityType,
    val value: String,
    val normalizedValue: String = value.lowercase(),
    val confidence: Float = 1.0f,
    val pageNumber: Int? = null
)

data class CollectionSummary(
    val id: String,
    val name: String,
    val isSystem: Boolean,
    val documentCount: Int
)

/**
 * Core domain representation of an indexed PDF document.
 * Original files and URIs are preserved without renaming or moving.
 */
data class Document(
    val id: String,
    val originalFilename: String,
    val originalUri: String,
    val contentHash: String,
    val fileSizeBytes: Long,
    val pageCount: Int,
    val isScanned: Boolean,
    val isEncrypted: Boolean,
    val documentType: DocumentType,
    val categories: List<DocumentType> = listOf(documentType),
    val title: String,
    val organization: String?,
    val documentDate: String?,
    val description: String,
    val extractedText: String,
    val tags: List<String> = emptyList(),
    val processingStatus: ProcessingStatus,
    val errorMessage: String?,
    val createdAt: Long,
    val lastIndexedAt: Long?
)

/**
 * Page-level extracted text and metadata for a PDF.
 */
data class DocumentPage(
    val pageNumber: Int,
    val text: String,
    val charCount: Int
)
