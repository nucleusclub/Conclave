package com.docmind.data.mapper

import com.docmind.core.database.entity.CollectionWithCountRow
import com.docmind.core.database.entity.DocumentChunkEntity
import com.docmind.core.database.entity.DocumentEntity
import com.docmind.core.database.entity.DocumentExtractedEntityEntity
import com.docmind.domain.model.CollectionSummary
import com.docmind.domain.model.Document
import com.docmind.domain.model.DocumentPage
import com.docmind.domain.model.DocumentType
import com.docmind.domain.model.EntityType
import com.docmind.domain.model.ExtractedEntity
import com.docmind.domain.model.ProcessingStatus

fun DocumentEntity.toDomain(): Document {
    val primaryType = runCatching { DocumentType.valueOf(documentType) }.getOrDefault(DocumentType.OTHER)
    val parsedCategories = categoriesCsv
        .split(',')
        .mapNotNull { token -> token.trim().takeIf { it.isNotEmpty() }?.let { runCatching { DocumentType.valueOf(it) }.getOrNull() } }
        .ifEmpty { listOf(primaryType) }

    return Document(
        id = id,
        originalFilename = originalFilename,
        originalUri = originalUri,
        contentHash = contentHash,
        fileSizeBytes = fileSizeBytes,
        pageCount = pageCount,
        isScanned = isScanned,
        isEncrypted = isEncrypted,
        documentType = primaryType,
        categories = parsedCategories,
        title = title,
        organization = organization,
        documentDate = documentDate,
        description = description,
        extractedText = extractedText,
        processingStatus = runCatching { ProcessingStatus.valueOf(processingStatus) }.getOrDefault(ProcessingStatus.PENDING),
        errorMessage = errorMessage,
        createdAt = createdAt,
        lastIndexedAt = lastIndexedAt
    )
}

fun Document.toEntity(): DocumentEntity = DocumentEntity(
    id = id,
    originalFilename = originalFilename,
    originalUri = originalUri,
    contentHash = contentHash,
    fileSizeBytes = fileSizeBytes,
    pageCount = pageCount,
    isScanned = isScanned,
    isEncrypted = isEncrypted,
    documentType = documentType.name,
    categoriesCsv = categories.joinToString(",") { it.name },
    title = title,
    organization = organization,
    documentDate = documentDate,
    description = description,
    extractedText = extractedText,
    processingStatus = processingStatus.name,
    errorMessage = errorMessage,
    createdAt = createdAt,
    lastIndexedAt = lastIndexedAt
)

fun DocumentChunkEntity.toDomainPage(): DocumentPage = DocumentPage(
    pageNumber = pageNumber,
    text = content,
    charCount = charCount
)

fun DocumentExtractedEntityEntity.toDomain(): ExtractedEntity = ExtractedEntity(
    type = runCatching { EntityType.valueOf(entityType) }.getOrDefault(EntityType.TOPIC),
    value = value,
    normalizedValue = normalizedValue,
    confidence = confidence,
    pageNumber = pageNumber
)

fun CollectionWithCountRow.toDomain(): CollectionSummary = CollectionSummary(
    id = id,
    name = name,
    isSystem = isSystem,
    documentCount = documentCount
)
