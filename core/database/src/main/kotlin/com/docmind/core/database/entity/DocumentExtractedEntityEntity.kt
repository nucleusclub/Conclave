package com.docmind.core.database.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "document_entities",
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
        Index(value = ["entity_type", "normalized_value"])
    ]
)
data class DocumentExtractedEntityEntity(
    @PrimaryKey
    val id: String,
    @ColumnInfo(name = "document_id")
    val documentId: String,
    @ColumnInfo(name = "entity_type")
    val entityType: String,
    val value: String,
    @ColumnInfo(name = "normalized_value")
    val normalizedValue: String,
    val confidence: Float,
    @ColumnInfo(name = "page_number")
    val pageNumber: Int?
)
