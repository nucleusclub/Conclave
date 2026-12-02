package com.docmind.core.background

import android.content.Context
import android.net.Uri
import androidx.documentfile.provider.DocumentFile
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters

class FolderScanWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val provider = applicationContext as? BackgroundDependenciesProvider
            ?: return Result.failure()

        val treeUriString = provider.docMindPreferences.watchedFolderUri
            ?: return Result.success()

        val treeUri = Uri.parse(treeUriString)
        val rootDir = DocumentFile.fromTreeUri(applicationContext, treeUri)
            ?: return Result.success()

        if (!rootDir.exists() || !rootDir.canRead()) {
            return Result.success()
        }

        val pdfUris = collectPdfUris(rootDir, maxFiles = MAX_SCAN_FILES)
        var enqueuedNew = false

        for (uri in pdfUris) {
            if (isStopped) break
            val result = provider.documentRepository.enqueuePdfUri(uri.toString())
            if (result.isSuccess) {
                enqueuedNew = true
            }
        }

        if (enqueuedNew) {
            provider.backgroundWorkScheduler.enqueueIndexing(
                requiresBatteryNotLow = provider.docMindPreferences.batteryAwareProcessing
            )
        }

        return Result.success()
    }

    private fun collectPdfUris(root: DocumentFile, maxFiles: Int): List<Uri> {
        val collected = ArrayList<Uri>()
        val queue = ArrayDeque<DocumentFile>()
        queue.add(root)

        while (queue.isNotEmpty() && collected.size < maxFiles) {
            val current = queue.removeFirst()
            for (child in current.listFiles()) {
                if (child.isDirectory) {
                    queue.add(child)
                } else if (child.isFile) {
                    val name = child.name ?: ""
                    val mime = child.type
                    if (mime.equals("application/pdf", ignoreCase = true) ||
                        name.endsWith(".pdf", ignoreCase = true)
                    ) {
                        collected.add(child.uri)
                        if (collected.size >= maxFiles) break
                    }
                }
            }
        }
        return collected
    }

    companion object {
        const val WORK_NAME = "docmind_folder_scan"
        const val PERIODIC_WORK_NAME = "docmind_periodic_folder_scan"
        private const val MAX_SCAN_FILES = 200
    }
}
