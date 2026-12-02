package com.docmind.core.database.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "documents",
    indices = [
        Index(value = ["content_hash"], unique = true),
        Index(value = ["processing_status"]),
        Index(value = ["last_indexed_at"])
    ]
)
data class DocumentEntity(
    @PrimaryKey
    val id: String,
    @ColumnInfo(name = "original_filename")
    val originalFilename: String,
    @ColumnInfo(name = "original_uri")
    val originalUri: String,
    @ColumnInfo(name = "content_hash")
    val contentHash: String,
    @ColumnInfo(name = "file_size_bytes")
    val fileSizeBytes: Long,
    @ColumnInfo(name = "page_count")
    val pageCount: Int,
    @ColumnInfo(name = "is_scanned")
    val isScanned: Boolean,
    @ColumnInfo(name = "is_encrypted")
    val isEncrypted: Boolean,
    @ColumnInfo(name = "document_type")
    val documentType: String,
    @ColumnInfo(name = "categories_csv")
    val categoriesCsv: String = "",
    val title: String,
    val organization: String?,
    @ColumnInfo(name = "document_date")
    val documentDate: String?,
    val description: String,
    @ColumnInfo(name = "extracted_text")
    val extractedText: String,
    @ColumnInfo(name = "processing_status")
    val processingStatus: String,
    @ColumnInfo(name = "error_message")
    val errorMessage: String?,
    @ColumnInfo(name = "created_at")
    val createdAt: Long,
    @ColumnInfo(name = "last_indexed_at")
    val lastIndexedAt: Long?
)
