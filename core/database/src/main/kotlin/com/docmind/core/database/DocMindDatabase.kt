package com.docmind.core.database

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.sqlite.db.SupportSQLiteDatabase
import com.docmind.core.database.dao.DocumentDao
import com.docmind.core.database.dao.EmbeddingDao
import com.docmind.core.database.dao.FtsSearchHelper
import com.docmind.core.database.dao.ProcessingJobDao
import com.docmind.core.database.entity.CollectionEntity
import com.docmind.core.database.entity.DocumentChunkEntity
import com.docmind.core.database.entity.DocumentCollectionCrossRef
import com.docmind.core.database.entity.DocumentEntity
import com.docmind.core.database.entity.DocumentExtractedEntityEntity
import com.docmind.core.database.entity.DocumentTagCrossRef
import com.docmind.core.database.entity.EmbeddingEntity
import com.docmind.core.database.entity.ProcessingJobEntity
import com.docmind.core.database.entity.TagEntity

@Database(
    entities = [
        DocumentEntity::class,
        DocumentChunkEntity::class,
        ProcessingJobEntity::class,
        DocumentExtractedEntityEntity::class,
        TagEntity::class,
        DocumentTagCrossRef::class,
        CollectionEntity::class,
        DocumentCollectionCrossRef::class,
        EmbeddingEntity::class
    ],
    version = 3,
    exportSchema = false
)
abstract class DocMindDatabase : RoomDatabase() {
    abstract fun documentDao(): DocumentDao
    abstract fun processingJobDao(): ProcessingJobDao
    abstract fun embeddingDao(): EmbeddingDao

    companion object {
        private const val DB_NAME = "docmind.db"

        @Volatile
        private var instance: DocMindDatabase? = null

        fun getInstance(context: Context): DocMindDatabase {
            return instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    DocMindDatabase::class.java,
                    DB_NAME
                )
                    .addCallback(object : Callback() {
                        override fun onCreate(db: SupportSQLiteDatabase) {
                            super.onCreate(db)
                            runCatching { db.execSQL(FtsSearchHelper.CREATE_FTS5_SQL) }
                        }

                        override fun onOpen(db: SupportSQLiteDatabase) {
                            super.onOpen(db)
                            runCatching { db.execSQL(FtsSearchHelper.CREATE_FTS5_SQL) }
                        }
                    })
                    .fallbackToDestructiveMigration()
                    .build()
                    .also { instance = it }
            }
        }
    }
}
