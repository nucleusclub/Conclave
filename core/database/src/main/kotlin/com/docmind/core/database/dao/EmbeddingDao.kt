package com.docmind.core.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.docmind.core.database.entity.EmbeddingEntity

@Dao
interface EmbeddingDao {

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertEmbeddings(embeddings: List<EmbeddingEntity>)

    @Query("SELECT * FROM chunk_embeddings")
    suspend fun getAllEmbeddings(): List<EmbeddingEntity>

    @Query("SELECT * FROM chunk_embeddings WHERE document_id = :documentId")
    suspend fun getEmbeddingsForDocument(documentId: String): List<EmbeddingEntity>

    @Query("DELETE FROM chunk_embeddings WHERE document_id = :documentId")
    suspend fun deleteEmbeddingsForDocument(documentId: String)

    @Query("DELETE FROM chunk_embeddings")
    suspend fun deleteAllEmbeddings()
}
