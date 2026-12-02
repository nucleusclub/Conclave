package com.docmind.core.ocr

import android.graphics.Bitmap
import android.net.Uri
import com.docmind.core.pdf.PdfBoxTextExtractor
import com.docmind.core.pdf.PdfPageRenderer
import com.docmind.domain.model.DocumentPage
import com.google.android.gms.tasks.Task
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

interface OcrProcessor {
    suspend fun enrichScannedPages(
        uri: Uri,
        pages: List<DocumentPage>,
        ocrEnabled: Boolean
    ): List<DocumentPage>
}

class MlKitOcrProcessor(
    private val pageRenderer: PdfPageRenderer
) : OcrProcessor {

    private val recognizer by lazy {
        TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
    }

    override suspend fun enrichScannedPages(
        uri: Uri,
        pages: List<DocumentPage>,
        ocrEnabled: Boolean
    ): List<DocumentPage> = withContext(Dispatchers.Default) {
        val targetPages = OcrDecisionPolicy.selectPagesForOcr(pages, ocrEnabled)
        if (targetPages.isEmpty()) return@withContext pages

        val targetPageNumbers = targetPages.map { it.pageNumber }.toSet()
        val updated = ArrayList<DocumentPage>(pages.size)

        for (page in pages) {
            if (page.pageNumber !in targetPageNumbers) {
                updated.add(page)
                continue
            }

            var bitmap: Bitmap? = null
            val ocrText = try {
                bitmap = pageRenderer.renderPagePreview(
                    uri = uri,
                    pageIndex = page.pageNumber - 1,
                    maxDimensionPx = 1600
                )
                if (bitmap != null) {
                    recognizeBitmap(bitmap)
                } else {
                    ""
                }
            } catch (_: Exception) {
                ""
            } finally {
                bitmap?.recycle()
            }

            val normalized = PdfBoxTextExtractor.normalizeText(ocrText)
            if (normalized.isNotBlank()) {
                val mergedText = if (page.text.isBlank()) normalized else "${page.text}\n$normalized"
                updated.add(
                    page.copy(
                        text = mergedText,
                        charCount = mergedText.count { !it.isWhitespace() }
                    )
                )
            } else {
                updated.add(page)
            }
        }
        updated
    }

    private suspend fun recognizeBitmap(bitmap: Bitmap): String {
        val image = InputImage.fromBitmap(bitmap, 0)
        val result = recognizer.process(image).awaitTask()
        return result.text ?: ""
    }

    private suspend fun <T> Task<T>.awaitTask(): T = suspendCancellableCoroutine { cont ->
        addOnSuccessListener { res -> cont.resume(res) }
        addOnFailureListener { err -> cont.resumeWithException(err) }
        addOnCanceledListener { cont.cancel() }
    }
}
