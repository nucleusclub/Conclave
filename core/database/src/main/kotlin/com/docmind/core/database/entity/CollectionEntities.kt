package com.docmind.core.database.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "collections",
    indices = [Index(value = ["name"], unique = true)]
)
data class CollectionEntity(
    @PrimaryKey
    val id: String,
    val name: String,
    @ColumnInfo(name = "is_system")
    val isSystem: Boolean
)

@Entity(
    tableName = "document_collections",
    primaryKeys = ["document_id", "collection_id"],
    foreignKeys = [
        ForeignKey(
            entity = DocumentEntity::class,
            parentColumns = ["id"],
            childColumns = ["document_id"],
            onDelete = ForeignKey.CASCADE
        ),
        ForeignKey(
            entity = CollectionEntity::class,
            parentColumns = ["id"],
            childColumns = ["collection_id"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index(value = ["collection_id"])]
)
data class DocumentCollectionCrossRef(
    @ColumnInfo(name = "document_id")
    val documentId: String,
    @ColumnInfo(name = "collection_id")
    val collectionId: String
)

data class CollectionWithCountRow(
    val id: String,
    val name: String,
    @ColumnInfo(name = "is_system")
    val isSystem: Boolean,
    @ColumnInfo(name = "document_count")
    val documentCount: Int
)
