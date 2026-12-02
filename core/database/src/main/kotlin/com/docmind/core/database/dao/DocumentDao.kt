package com.docmind.core.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import com.docmind.core.database.entity.CollectionEntity
import com.docmind.core.database.entity.CollectionWithCountRow
import com.docmind.core.database.entity.DocumentChunkEntity
import com.docmind.core.database.entity.DocumentCollectionCrossRef
import com.docmind.core.database.entity.DocumentEntity
import com.docmind.core.database.entity.DocumentExtractedEntityEntity
import com.docmind.core.database.entity.DocumentTagCrossRef
import com.docmind.core.database.entity.TagEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface DocumentDao {

    @Query("SELECT * FROM documents ORDER BY created_at DESC")
    fun observeAllDocuments(): Flow<List<DocumentEntity>>

    @Query("SELECT * FROM documents ORDER BY created_at DESC")
    suspend fun getAllDocuments(): List<DocumentEntity>

    @Query("SELECT * FROM document_chunks")
    suspend fun getAllChunks(): List<DocumentChunkEntity>

    @Query("SELECT DISTINCT organization FROM documents WHERE organization IS NOT NULL AND organization != '' ORDER BY organization ASC")
    suspend fun getDistinctOrganizations(): List<String>

    @Query("SELECT name FROM tags ORDER BY name ASC")
    suspend fun getAllTagNames(): List<String>

    @Query("SELECT * FROM documents WHERE id = :id")
    fun observeDocumentById(id: String): Flow<DocumentEntity?>

    @Query("SELECT COUNT(*) FROM documents")
    fun observeDocumentCount(): Flow<Int>

    @Query("SELECT COUNT(*) FROM documents WHERE processing_status IN ('PENDING', 'PROCESSING')")
    fun observePendingCount(): Flow<Int>

    @Query("SELECT * FROM documents WHERE id = :id LIMIT 1")
    suspend fun getDocumentById(id: String): DocumentEntity?

    @Query("SELECT * FROM documents WHERE processing_status IN ('PENDING', 'PROCESSING') ORDER BY created_at ASC")
    suspend fun getPendingOrInterruptedDocuments(): List<DocumentEntity>

    @Query("UPDATE documents SET processing_status = 'PENDING', error_message = NULL")
    suspend fun markAllDocumentsPending()

    @Query("UPDATE documents SET processing_status = 'PENDING', error_message = NULL WHERE processing_status = 'FAILED'")
    suspend fun markFailedDocumentsPending()

    @Query("SELECT * FROM documents WHERE content_hash = :contentHash LIMIT 1")
    suspend fun getByContentHash(contentHash: String): DocumentEntity?

    @Query("SELECT * FROM document_chunks WHERE document_id = :documentId ORDER BY page_number ASC, chunk_index ASC")
    suspend fun getChunksForDocument(documentId: String): List<DocumentChunkEntity>

    @Query("SELECT * FROM document_entities WHERE document_id = :documentId ORDER BY entity_type ASC, confidence DESC")
    suspend fun getEntitiesForDocument(documentId: String): List<DocumentExtractedEntityEntity>

    @Query(
        """
        SELECT t.name FROM tags t
        INNER JOIN document_tags dt ON t.id = dt.tag_id
        WHERE dt.document_id = :documentId
        ORDER BY t.name ASC
        """
    )
    suspend fun getTagNamesForDocument(documentId: String): List<String>

    @Query(
        """
        SELECT c.id, c.name, c.is_system, COUNT(dc.document_id) AS document_count
        FROM collections c
        INNER JOIN document_collections dc ON c.id = dc.collection_id
        GROUP BY c.id, c.name, c.is_system
        ORDER BY document_count DESC, c.name ASC
        """
    )
    fun observeCollectionsWithCounts(): Flow<List<CollectionWithCountRow>>

    @Query(
        """
        SELECT d.* FROM documents d
        INNER JOIN document_collections dc ON d.id = dc.document_id
        WHERE dc.collection_id = :collectionId
        ORDER BY d.created_at DESC
        """
    )
    fun observeDocumentsInCollection(collectionId: String): Flow<List<DocumentEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertDocument(document: DocumentEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertChunks(chunks: List<DocumentChunkEntity>)

    @Query("DELETE FROM document_chunks WHERE document_id = :documentId")
    suspend fun deleteChunksForDocument(documentId: String)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertEntities(entities: List<DocumentExtractedEntityEntity>)

    @Query("DELETE FROM document_entities WHERE document_id = :documentId")
    suspend fun deleteEntitiesForDocument(documentId: String)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertTags(tags: List<TagEntity>)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertDocumentTagRefs(refs: List<DocumentTagCrossRef>)

    @Query("DELETE FROM document_tags WHERE document_id = :documentId")
    suspend fun deleteTagRefsForDocument(documentId: String)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertCollections(collections: List<CollectionEntity>)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertDocumentCollectionRefs(refs: List<DocumentCollectionCrossRef>)

    @Query("DELETE FROM document_collections WHERE document_id = :documentId")
    suspend fun deleteCollectionRefsForDocument(documentId: String)

    @Transaction
    suspend fun upsertDocumentIntelligence(
        document: DocumentEntity,
        chunks: List<DocumentChunkEntity>,
        entities: List<DocumentExtractedEntityEntity>,
        tags: List<TagEntity>,
        tagRefs: List<DocumentTagCrossRef>,
        collections: List<CollectionEntity>,
        collectionRefs: List<DocumentCollectionCrossRef>
    ) {
        upsertDocument(document)

        deleteChunksForDocument(document.id)
        if (chunks.isNotEmpty()) insertChunks(chunks)

        deleteEntitiesForDocument(document.id)
        if (entities.isNotEmpty()) insertEntities(entities)

        deleteTagRefsForDocument(document.id)
        if (tags.isNotEmpty()) insertTags(tags)
        if (tagRefs.isNotEmpty()) insertDocumentTagRefs(tagRefs)

        deleteCollectionRefsForDocument(document.id)
        if (collections.isNotEmpty()) insertCollections(collections)
        if (collectionRefs.isNotEmpty()) insertDocumentCollectionRefs(collectionRefs)
    }

    @Query("DELETE FROM documents WHERE id = :documentId")
    suspend fun deleteDocumentById(documentId: String)

    @Query("DELETE FROM documents")
    suspend fun deleteAllDocuments()

    @Query("DELETE FROM tags")
    suspend fun deleteAllTags()

    @Query("DELETE FROM collections")
    suspend fun deleteAllCollections()
}
