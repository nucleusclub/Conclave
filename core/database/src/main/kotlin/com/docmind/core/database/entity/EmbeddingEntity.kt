package com.docmind.core.database.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "chunk_embeddings",
    foreignKeys = [
        ForeignKey(
            entity = DocumentEntity::class,
            parentColumns = ["id"],
            childColumns = ["document_id"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index(value = ["document_id"]),
        Index(value = ["model_id"])
    ]
)
data class EmbeddingEntity(
    @PrimaryKey
    @ColumnInfo(name = "chunk_id")
    val chunkId: String,
    @ColumnInfo(name = "document_id")
    val documentId: String,
    @ColumnInfo(name = "model_id")
    val modelId: String,
    val dimensions: Int,
    val vector: ByteArray
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is EmbeddingEntity) return false
        return chunkId == other.chunkId &&
            documentId == other.documentId &&
            modelId == other.modelId &&
            dimensions == other.dimensions &&
            vector.contentEquals(other.vector)
    }

    override fun hashCode(): Int {
        var result = chunkId.hashCode()
        result = 31 * result + documentId.hashCode()
        result = 31 * result + modelId.hashCode()
        result = 31 * result + dimensions
        result = 31 * result + vector.contentHashCode()
        return result
    }
}
