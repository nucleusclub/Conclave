package com.docmind.core.background

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters

class DocumentIndexWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val provider = applicationContext as? BackgroundDependenciesProvider
            ?: return Result.failure()

        val pendingDocs = provider.documentDao.getPendingOrInterruptedDocuments()
        if (pendingDocs.isEmpty()) return Result.success()

        var anyTransientFailure = false
        for (doc in pendingDocs) {
            if (isStopped) {
                return Result.retry()
            }
            val result = provider.documentRepository.processDocumentById(doc.id)
            if (result.isFailure) {
                anyTransientFailure = true
            }
        }

        return if (anyTransientFailure && runAttemptCount < MAX_ATTEMPTS) {
            Result.retry()
        } else {
            Result.success()
        }
    }

    companion object {
        const val WORK_NAME = "docmind_document_index"
        private const val MAX_ATTEMPTS = 3
    }
}
