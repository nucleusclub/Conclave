package com.docmind.core.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.docmind.core.database.entity.ProcessingJobEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface ProcessingJobDao {

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertJob(job: ProcessingJobEntity)

    @Query("SELECT * FROM processing_jobs WHERE document_id = :documentId LIMIT 1")
    suspend fun getJobByDocumentId(documentId: String): ProcessingJobEntity?

    @Query("SELECT * FROM processing_jobs ORDER BY updated_at DESC")
    fun observeAllJobs(): Flow<List<ProcessingJobEntity>>

    @Query("DELETE FROM processing_jobs")
    suspend fun deleteAllJobs()
}
