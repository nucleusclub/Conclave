package com.docmind.domain.repository

import com.docmind.domain.model.CollectionSummary
import com.docmind.domain.model.Document
import com.docmind.domain.model.DocumentPage
import com.docmind.domain.model.ExtractedEntity
import kotlinx.coroutines.flow.Flow

interface DocumentRepository {
    fun observeAllDocuments(): Flow<List<Document>>
    fun observeDocumentById(id: String): Flow<Document?>
    fun observeDocumentCount(): Flow<Int>
    fun observePendingCount(): Flow<Int>
    fun observeCollections(): Flow<List<CollectionSummary>>
    fun observeDocumentsInCollection(collectionId: String): Flow<List<Document>>
    suspend fun getDocumentByHash(contentHash: String): Document?
    suspend fun getDocumentPages(documentId: String): List<DocumentPage>
    suspend fun getDocumentEntities(documentId: String): List<ExtractedEntity>
    suspend fun getDocumentTags(documentId: String): List<String>
    suspend fun importPdfUri(uriString: String): Result<Document>
    suspend fun enqueuePdfUri(uriString: String): Result<Document>
    suspend fun processDocumentById(documentId: String): Result<Document>
    suspend fun markAllForReindex()
    suspend fun retryFailedDocuments()
    suspend fun deleteDocumentIndex(documentId: String)
    suspend fun clearAllIndexedData()
}
