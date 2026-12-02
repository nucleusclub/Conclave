package com.docmind.core.pdf

import android.content.Context
import com.docmind.domain.model.DocumentPage
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.io.MemoryUsageSetting
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.encryption.InvalidPasswordException
import com.tom_roush.pdfbox.text.PDFTextStripper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.InputStream
import java.util.concurrent.atomic.AtomicBoolean

interface PdfTextExtractor {
    suspend fun extract(inputStream: InputStream): PdfExtractionResult
}

class PdfBoxTextExtractor(
    private val context: Context
) : PdfTextExtractor {

    override suspend fun extract(inputStream: InputStream): PdfExtractionResult = withContext(Dispatchers.IO) {
        ensureInitialized(context)
        try {
            // Use temp-file backing so large PDFs do not exhaust heap on budget devices.
            PDDocument.load(inputStream, MemoryUsageSetting.setupTempFileOnly()).use { document ->
                if (document.isEncrypted) {
                    return@withContext PdfExtractionResult.Encrypted("PDF is encrypted and requires a password.")
                }

                val pageCount = document.numberOfPages
                val info = document.documentInformation
                val metadata = PdfMetadata(
                    title = info?.title?.trim()?.takeIf { it.isNotEmpty() },
                    author = info?.author?.trim()?.takeIf { it.isNotEmpty() },
                    subject = info?.subject?.trim()?.takeIf { it.isNotEmpty() },
                    creator = info?.creator?.trim()?.takeIf { it.isNotEmpty() },
                    keywords = info?.keywords?.trim()?.takeIf { it.isNotEmpty() }
                )

                if (pageCount <= 0) {
                    return@withContext PdfExtractionResult.Success(
                        metadata = metadata,
                        pages = emptyList(),
                        pageCount = 0,
                        isScanned = false
                    )
                }

                val stripper = PDFTextStripper()
                val pages = ArrayList<DocumentPage>(pageCount)
                var totalMeaningfulChars = 0

                for (pageNumber in 1..pageCount) {
                    stripper.startPage = pageNumber
                    stripper.endPage = pageNumber
                    val rawText = stripper.getText(document) ?: ""
                    val normalized = normalizeText(rawText)
                    val meaningfulChars = normalized.count { !it.isWhitespace() }
                    totalMeaningfulChars += meaningfulChars
                    pages.add(
                        DocumentPage(
                            pageNumber = pageNumber,
                            text = normalized,
                            charCount = meaningfulChars
                        )
                    )
                }

                val avgCharsPerPage = totalMeaningfulChars.toFloat() / pageCount.toFloat()
                val isScanned = avgCharsPerPage < SCANNED_CHAR_THRESHOLD

                PdfExtractionResult.Success(
                    metadata = metadata,
                    pages = pages,
                    pageCount = pageCount,
                    isScanned = isScanned
                )
            }
        } catch (e: InvalidPasswordException) {
            PdfExtractionResult.Encrypted(e.message ?: "PDF is password protected.")
        } catch (e: Exception) {
            PdfExtractionResult.Corrupted(e.message ?: "Unable to parse PDF file.")
        }
    }

    companion object {
        private const val SCANNED_CHAR_THRESHOLD = 25f
        private val initialized = AtomicBoolean(false)

        fun ensureInitialized(context: Context) {
            if (initialized.compareAndSet(false, true)) {
                PDFBoxResourceLoader.init(context.applicationContext)
            }
        }

        fun normalizeText(raw: String): String {
            return raw
                .replace("\r\n", "\n")
                .replace('\r', '\n')
                .lines()
                .joinToString("\n") { line -> line.trim().replace(Regex("[ \\t]+"), " ") }
                .replace(Regex("\n{3,}"), "\n\n")
                .trim()
        }
    }
}
