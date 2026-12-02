package com.docmind.core.llm

import android.app.ActivityManager
import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

data class GgufModelInfo(
    val name: String,
    val sizeBytes: Long,
    val path: String
)

data class DeviceRamStatus(
    val totalRamBytes: Long,
    val availableRamBytes: Long,
    val supportsSmallLlm: Boolean
)

class GgufModelManager(private val context: Context) {

    private val modelsDir: File
        get() = File(context.filesDir, "models").apply { mkdirs() }

    fun getDeviceRamStatus(): DeviceRamStatus {
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        val memInfo = ActivityManager.MemoryInfo()
        am?.getMemoryInfo(memInfo)
        val total = memInfo.totalMem
        val avail = memInfo.availMem
        // Require at least 3 GB total RAM and 900 MB currently available before loading a quantized 1B+ LLM.
        val supported = total >= 3_000_000_000L && avail >= 900_000_000L
        return DeviceRamStatus(
            totalRamBytes = total,
            availableRamBytes = avail,
            supportsSmallLlm = supported
        )
    }

    fun getInstalledModel(): GgufModelInfo? {
        val gguf = modelsDir.listFiles()
            ?.firstOrNull { it.isFile && it.name.endsWith(".gguf", ignoreCase = true) && it.length() > 0L }
            ?: return null
        return GgufModelInfo(name = gguf.name, sizeBytes = gguf.length(), path = gguf.absolutePath)
    }

    suspend fun importGgufModel(uri: Uri): Result<GgufModelInfo> = withContext(Dispatchers.IO) {
        runCatching {
            val resolver = context.contentResolver
            val filename = resolveDisplayName(uri)
            if (!filename.endsWith(".gguf", ignoreCase = true)) {
                throw IllegalArgumentException("Please select a .gguf quantized model file.")
            }

            // Remove any previous GGUF model to conserve device storage.
            removeInstalledModel()

            val target = File(modelsDir, filename)
            resolver.openInputStream(uri)?.use { input ->
                val header = ByteArray(4)
                val readHeader = input.read(header)
                if (readHeader < 4 || !isValidGgufHeader(header)) {
                    throw IllegalArgumentException("Invalid GGUF file header.")
                }
                FileOutputStream(target).use { output ->
                    output.write(header, 0, readHeader)
                    input.copyTo(output, bufferSize = 32 * 1024)
                }
            } ?: throw IllegalStateException("Unable to open GGUF model stream.")

            GgufModelInfo(name = target.name, sizeBytes = target.length(), path = target.absolutePath)
        }
    }

    fun removeInstalledModel() {
        modelsDir.listFiles()
            ?.filter { it.isFile && it.name.endsWith(".gguf", ignoreCase = true) }
            ?.forEach { it.delete() }
    }

    private fun resolveDisplayName(uri: Uri): String {
        var name = uri.lastPathSegment?.substringAfterLast('/') ?: "model.gguf"
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) {
                val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (idx != -1) {
                    cursor.getString(idx)?.takeIf { it.isNotBlank() }?.let { name = it }
                }
            }
        }
        return name
    }

    companion object {
        internal fun isValidGgufHeader(bytes: ByteArray): Boolean {
            return bytes.size >= 4 &&
                bytes[0] == 'G'.code.toByte() &&
                bytes[1] == 'G'.code.toByte() &&
                bytes[2] == 'U'.code.toByte() &&
                bytes[3] == 'F'.code.toByte()
        }
    }
}
