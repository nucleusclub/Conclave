package com.docmind.data.repository

import android.content.ContentResolver
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import com.docmind.core.database.dao.DocumentDao
import com.docmind.core.database.dao.EmbeddingDao
import com.docmind.core.database.dao.FtsSearchHelper
import com.docmind.core.database.dao.ProcessingJobDao
import com.docmind.core.database.entity.CollectionEntity
import com.docmind.core.database.entity.DocumentChunkEntity
import com.docmind.core.database.entity.DocumentCollectionCrossRef
import com.docmind.core.database.entity.DocumentExtractedEntityEntity
import com.docmind.core.database.entity.DocumentTagCrossRef
import com.docmind.core.database.entity.EmbeddingEntity
import com.docmind.core.database.entity.ProcessingJobEntity
import com.docmind.core.database.entity.TagEntity
import com.docmind.core.embeddings.EmbeddingEngine
import com.docmind.core.embeddings.VectorCodec
import com.docmind.core.ocr.OcrProcessor
import com.docmind.core.pdf.PdfExtractionResult
import com.docmind.core.pdf.PdfHasher
import com.docmind.core.pdf.PdfTextExtractor
import com.docmind.data.mapper.toDomain
import com.docmind.data.mapper.toDomainPage
import com.docmind.data.mapper.toEntity
import com.docmind.domain.model.CollectionSummary
import com.docmind.domain.model.Document
import com.docmind.domain.model.DocumentPage
import com.docmind.domain.model.DocumentType
import com.docmind.domain.model.ExtractedEntity
import com.docmind.domain.model.ProcessingStatus
import com.docmind.domain.repository.DocumentRepository
import com.docmind.ml.DocumentIntelligenceEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.util.UUID

class DocumentRepositoryImpl(
    private val context: Context,
    private val documentDao: DocumentDao,
    private val processingJobDao: ProcessingJobDao,
    private val pdfTextExtractor: PdfTextExtractor,
    private val intelligenceEngine: DocumentIntelligenceEngine = DocumentIntelligenceEngine(),
    private val ftsSearchHelper: FtsSearchHelper? = null,
    private val embeddingDao: EmbeddingDao? = null,
    private val embeddingEngine: EmbeddingEngine? = null,
    private val ocrProcessor: OcrProcessor? = null,
    private val isOcrEnabled: () -> Boolean = { true },
    private val isSemanticEnabled: () -> Boolean = { true }
) : DocumentRepository {

    override fun observeAllDocuments(): Flow<List<Document>> =
        documentDao.observeAllDocuments().map { list -> list.map { it.toDomain() } }

    override fun observeDocumentById(id: String): Flow<Document?> =
        documentDao.observeDocumentById(id).map { it?.toDomain() }

    override fun observeDocumentCount(): Flow<Int> =
        documentDao.observeDocumentCount()

    override fun observePendingCount(): Flow<Int> =
        documentDao.observePendingCount()

    override fun observeCollections(): Flow<List<CollectionSummary>> =
        documentDao.observeCollectionsWithCounts().map { rows -> rows.map { it.toDomain() } }

    override fun observeDocumentsInCollection(collectionId: String): Flow<List<Document>> =
        documentDao.observeDocumentsInCollection(collectionId).map { list -> list.map { it.toDomain() } }

    override suspend fun getDocumentByHash(contentHash: String): Document? =
        documentDao.getByContentHash(contentHash)?.toDomain()

    override suspend fun getDocumentPages(documentId: String): List<DocumentPage> =
        documentDao.getChunksForDocument(documentId).map { it.toDomainPage() }

    override suspend fun getDocumentEntities(documentId: String): List<ExtractedEntity> =
        documentDao.getEntitiesForDocument(documentId).map { it.toDomain() }

    override suspend fun getDocumentTags(documentId: String): List<String> =
        documentDao.getTagNamesForDocument(documentId)

    override suspend fun importPdfUri(uriString: String): Result<Document> {
        val enqueued = enqueuePdfUri(uriString)
        val doc = enqueued.getOrElse { return Result.failure(it) }
        return if (doc.processingStatus == ProcessingStatus.COMPLETED) {
            Result.success(doc)
        } else {
            processDocumentById(doc.id)
        }
    }

    override suspend fun enqueuePdfUri(uriString: String): Result<Document> = withContext(Dispatchers.IO) {
        runCatching {
            val uri = Uri.parse(uriString)
            val resolver = context.contentResolver

            takePersistablePermissionIfSupported(resolver, uri)

            val (filename, fileSize) = queryDisplayNameAndSize(resolver, uri)
            val mimeType = resolver.getType(uri)
            if (!isSupportedPdf(mimeType, filename)) {
                throw IllegalArgumentException("Unsupported file type: $filename ($mimeType). Only PDF files are supported.")
            }

            val contentHash = resolver.openInputStream(uri)?.use { stream ->
                PdfHasher.sha256(stream)
            } ?: throw IllegalStateException("Unable to open PDF stream for hashing.")

            documentDao.getByContentHash(contentHash)?.let { existing ->
                return@runCatching existing.toDomain()
            }

            val now = System.currentTimeMillis()
            val documentId = UUID.randomUUID().toString()
            val jobId = UUID.randomUUID().toString()

            val pendingDoc = Document(
                id = documentId,
                originalFilename = filename,
                originalUri = uriString,
                contentHash = contentHash,
                fileSizeBytes = fileSize,
                pageCount = 0,
                isScanned = false,
                isEncrypted = false,
                documentType = DocumentType.OTHER,
                categories = listOf(DocumentType.OTHER),
                title = filename.removeSuffix(".pdf").removeSuffix(".PDF"),
                organization = null,
                documentDate = null,
                description = "Queued for background indexing...",
                extractedText = "",
                tags = emptyList(),
                processingStatus = ProcessingStatus.PENDING,
                errorMessage = null,
                createdAt = now,
                lastIndexedAt = null
            )
            documentDao.upsertDocument(pendingDoc.toEntity())
            processingJobDao.upsertJob(
                ProcessingJobEntity(
                    id = jobId,
                    documentId = documentId,
                    status = ProcessingStatus.PENDING.name,
                    stage = "QUEUED",
                    attemptCount = 0,
                    errorMessage = null,
                    updatedAt = now
                )
            )
            pendingDoc
        }
    }

    override suspend fun processDocumentById(documentId: String): Result<Document> = withContext(Dispatchers.IO) {
        runCatching {
            val existingEntity = documentDao.getDocumentById(documentId)
                ?: throw IllegalStateException("Document $documentId not found.")
            val existingDoc = existingEntity.toDomain()
            val uri = Uri.parse(existingDoc.originalUri)
            val resolver = context.contentResolver

            val existingJob = processingJobDao.getJobByDocumentId(documentId)
            val jobId = existingJob?.id ?: UUID.randomUUID().toString()
            val nextAttempt = (existingJob?.attemptCount ?: 0) + 1
            val startTime = System.currentTimeMillis()

            documentDao.upsertDocument(
                existingDoc.copy(
                    processingStatus = ProcessingStatus.PROCESSING,
                    errorMessage = null
                ).toEntity()
            )
            processingJobDao.upsertJob(
                ProcessingJobEntity(
                    id = jobId,
                    documentId = documentId,
                    status = ProcessingStatus.PROCESSING.name,
                    stage = "PDF_TEXT_EXTRACTION",
                    attemptCount = nextAttempt,
                    errorMessage = null,
                    updatedAt = startTime
                )
            )

            val extraction = resolver.openInputStream(uri)?.use { stream ->
                pdfTextExtractor.extract(stream)
            } ?: PdfExtractionResult.Corrupted("Unable to open PDF input stream.")

            if (extraction !is PdfExtractionResult.Success) {
                val failedAt = System.currentTimeMillis()
                val failedDoc = when (extraction) {
                    is PdfExtractionResult.Encrypted -> existingDoc.copy(
                        isEncrypted = true,
                        processingStatus = ProcessingStatus.FAILED,
                        errorMessage = extraction.message
                    )
                    is PdfExtractionResult.Corrupted -> existingDoc.copy(
                        processingStatus = ProcessingStatus.FAILED,
                        errorMessage = extraction.message
                    )
                    is PdfExtractionResult.Success -> error("Unreachable")
                }
                documentDao.upsertDocument(failedDoc.toEntity())
                processingJobDao.upsertJob(
                    ProcessingJobEntity(
                        id = jobId,
                        documentId = documentId,
                        status = ProcessingStatus.FAILED.name,
                        stage = "PDF_TEXT_EXTRACTION",
                        attemptCount = nextAttempt,
                        errorMessage = failedDoc.errorMessage,
                        updatedAt = failedAt
                    )
                )
                return@runCatching failedDoc
            }

            // Run OCR only on pages with insufficient embedded text when OCR is enabled.
            val enrichedPages = if (ocrProcessor != null && isOcrEnabled() && extraction.isScanned) {
                processingJobDao.upsertJob(
                    ProcessingJobEntity(
                        id = jobId,
                        documentId = documentId,
                        status = ProcessingStatus.PROCESSING.name,
                        stage = "OCR_FALLBACK",
                        attemptCount = nextAttempt,
                        errorMessage = null,
                        updatedAt = System.currentTimeMillis()
                    )
                )
                ocrProcessor.enrichScannedPages(uri, extraction.pages, ocrEnabled = true)
            } else {
                extraction.pages
            }

            val analysis = intelligenceEngine.analyze(
                filename = existingDoc.originalFilename,
                metadataTitle = extraction.metadata.title,
                metadataAuthor = extraction.metadata.author,
                pages = enrichedPages,
                isScanned = extraction.isScanned
            )

            val completedAt = System.currentTimeMillis()
            val combinedText = enrichedPages.joinToString("\n\n") { it.text }.trim()
            val finalDoc = existingDoc.copy(
                pageCount = extraction.pageCount,
                isScanned = extraction.isScanned,
                isEncrypted = false,
                documentType = analysis.primaryType,
                categories = analysis.categories,
                title = analysis.title,
                organization = analysis.primaryOrganization,
                documentDate = analysis.primaryDate,
                description = analysis.description,
                extractedText = combinedText,
                tags = analysis.tags,
                processingStatus = ProcessingStatus.COMPLETED,
                errorMessage = null,
                lastIndexedAt = completedAt
            )

            val chunks = enrichedPages.mapIndexed { index, page ->
                DocumentChunkEntity(
                    id = "${documentId}_p${page.pageNumber}",
                    documentId = documentId,
                    pageNumber = page.pageNumber,
                    chunkIndex = index,
                    content = page.text,
                    charCount = page.charCount
                )
            }

            val entityRows = analysis.entities.mapIndexed { index, entity ->
                DocumentExtractedEntityEntity(
                    id = "${documentId}_e$index",
                    documentId = documentId,
                    entityType = entity.type.name,
                    value = entity.value,
                    normalizedValue = entity.normalizedValue,
                    confidence = entity.confidence,
                    pageNumber = entity.pageNumber
                )
            }

            val tagRows = analysis.tags.map { tag ->
                TagEntity(id = stableSlugId("tag", tag), name = tag)
            }
            val tagRefs = tagRows.map { tag ->
                DocumentTagCrossRef(documentId = documentId, tagId = tag.id)
            }

            val collectionRows = analysis.collections.map { collectionName ->
                CollectionEntity(id = stableSlugId("col", collectionName), name = collectionName, isSystem = true)
            }
            val collectionRefs = collectionRows.map { col ->
                DocumentCollectionCrossRef(documentId = documentId, collectionId = col.id)
            }

            documentDao.upsertDocumentIntelligence(
                document = finalDoc.toEntity(),
                chunks = chunks,
                entities = entityRows,
                tags = tagRows,
                tagRefs = tagRefs,
                collections = collectionRows,
                collectionRefs = collectionRefs
            )

            ftsSearchHelper?.indexDocumentChunks(
                documentId = documentId,
                title = finalDoc.title,
                originalFilename = finalDoc.originalFilename,
                organization = finalDoc.organization.orEmpty(),
                tagsText = analysis.tags.joinToString(" "),
                entitiesText = analysis.entities.joinToString(" ") { it.value },
                chunks = chunks.map { Triple(it.id, it.pageNumber, it.content) }
            )

            if (embeddingDao != null && embeddingEngine != null && isSemanticEnabled() && chunks.isNotEmpty()) {
                val embeddingRows = chunks.mapNotNull { chunk ->
                    if (chunk.content.isBlank()) return@mapNotNull null
                    val vec = embeddingEngine.embed(chunk.content)
                    EmbeddingEntity(
                        chunkId = chunk.id,
                        documentId = documentId,
                        modelId = embeddingEngine.modelId,
                        dimensions = vec.size,
                        vector = VectorCodec.toByteArray(vec)
                    )
                }
                if (embeddingRows.isNotEmpty()) {
                    embeddingDao.insertEmbeddings(embeddingRows)
                }
            }

            processingJobDao.upsertJob(
                ProcessingJobEntity(
                    id = jobId,
                    documentId = documentId,
                    status = ProcessingStatus.COMPLETED.name,
                    stage = "COMPLETED",
                    attemptCount = nextAttempt,
                    errorMessage = null,
                    updatedAt = completedAt
                )
            )
            finalDoc
        }
    }

    override suspend fun markAllForReindex() {
        documentDao.markAllDocumentsPending()
    }

    override suspend fun retryFailedDocuments() {
        documentDao.markFailedDocumentsPending()
    }

    override suspend fun deleteDocumentIndex(documentId: String) {
        ftsSearchHelper?.deleteDocumentFromFts(documentId)
        embeddingDao?.deleteEmbeddingsForDocument(documentId)
        documentDao.deleteDocumentById(documentId)
    }

    override suspend fun clearAllIndexedData() {
        ftsSearchHelper?.clearFtsIndex()
        embeddingDao?.deleteAllEmbeddings()
        processingJobDao.deleteAllJobs()
        documentDao.deleteAllTags()
        documentDao.deleteAllCollections()
        documentDao.deleteAllDocuments()
    }

    private fun takePersistablePermissionIfSupported(resolver: ContentResolver, uri: Uri) {
        runCatching {
            resolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    }

    private fun queryDisplayNameAndSize(resolver: ContentResolver, uri: Uri): Pair<String, Long> {
        var name = uri.lastPathSegment?.substringAfterLast('/') ?: "document.pdf"
        var size = 0L
        resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) {
                val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                if (nameIdx != -1) {
                    cursor.getString(nameIdx)?.takeIf { it.isNotBlank() }?.let { name = it }
                }
                if (sizeIdx != -1 && !cursor.isNull(sizeIdx)) {
                    size = cursor.getLong(sizeIdx)
                }
            }
        }
        return name to size
    }

    companion object {
        internal fun stableSlugId(prefix: String, value: String): String {
            val slug = value.lowercase().replace(Regex("[^a-z0-9]+"), "_").trim('_')
            return "${prefix}_$slug"
        }

        internal fun isSupportedPdf(mimeType: String?, filename: String): Boolean {
            val mimeMatches = mimeType.equals("application/pdf", ignoreCase = true)
            val extMatches = filename.endsWith(".pdf", ignoreCase = true)
            return mimeMatches || extMatches
        }

        internal fun buildDescription(pageCount: Int, isScanned: Boolean, text: String): String {
            if (isScanned && text.isBlank()) {
                return "Scanned PDF ($pageCount pages). OCR will extract text in background."
            }
            val snippet = text.lineSequence()
                .map { it.trim() }
                .filter { it.isNotEmpty() }
                .take(3)
                .joinToString(" ")
                .take(180)
            return snippet.ifBlank { "PDF document ($pageCount pages)" }
        }
    }
}
