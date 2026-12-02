package com.docmind.core.pdf

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.min

/**
 * Renders a single PDF page to a bounded Bitmap for lightweight preview.
 * Always closes PdfRenderer.Page, PdfRenderer, and ParcelFileDescriptor immediately.
 */
class PdfPageRenderer(private val context: Context) {

    suspend fun renderPagePreview(
        uri: Uri,
        pageIndex: Int = 0,
        maxDimensionPx: Int = 900
    ): Bitmap? = withContext(Dispatchers.IO) {
        val pfd = context.contentResolver.openFileDescriptor(uri, "r") ?: return@withContext null
        pfd.use { descriptor ->
            PdfRenderer(descriptor).use { renderer ->
                if (pageIndex < 0 || pageIndex >= renderer.pageCount) return@withContext null
                renderer.openPage(pageIndex).use { page ->
                    val scale = min(
                        maxDimensionPx.toFloat() / page.width.coerceAtLeast(1),
                        maxDimensionPx.toFloat() / page.height.coerceAtLeast(1)
                    ).coerceAtMost(2.0f)

                    val width = (page.width * scale).toInt().coerceAtLeast(1)
                    val height = (page.height * scale).toInt().coerceAtLeast(1)

                    val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
                    bitmap.eraseColor(Color.WHITE)
                    page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                    bitmap
                }
            }
        }
    }
}
