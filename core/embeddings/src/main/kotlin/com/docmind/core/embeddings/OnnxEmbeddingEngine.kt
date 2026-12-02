package com.docmind.core.embeddings

import android.content.Context
import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.nio.LongBuffer

interface EmbeddingEngine {
    val modelId: String
    val dimensions: Int
    suspend fun embed(text: String): FloatArray
    fun isOnnxModelAvailable(): Boolean
    fun unload()
}

/**
 * Local embedding engine backed by ONNX Runtime Mobile when an optional quantized
 * MiniLM-L6-v2 ONNX model is present in app storage, with a lightweight deterministic
 * hashed n-gram projection fallback so offline semantic similarity works out of the box.
 */
class OnnxEmbeddingEngine(
    private val context: Context
) : EmbeddingEngine {

    private val mutex = Mutex()
    private var env: OrtEnvironment? = null
    private var session: OrtSession? = null
    private var vocab: Map<String, Int>? = null

    private val modelFile: File
        get() = File(context.filesDir, "models/minilm_l6_v2_int8.onnx")

    private val vocabFile: File
        get() = File(context.filesDir, "models/vocab.txt")

    override val modelId: String
        get() = if (isOnnxModelAvailable()) "minilm-l6-v2-onnx" else "local-ngram-128"

    override val dimensions: Int
        get() = if (isOnnxModelAvailable()) 384 else FALLBACK_DIMS

    override fun isOnnxModelAvailable(): Boolean =
        modelFile.exists() && modelFile.length() > 0L && vocabFile.exists()

    override suspend fun embed(text: String): FloatArray = withContext(Dispatchers.Default) {
        if (text.isBlank()) {
            return@withContext FloatArray(dimensions)
        }
        if (isOnnxModelAvailable()) {
            runCatching { embedWithOnnx(text) }.getOrElse { LocalVectorProjector.project(text, FALLBACK_DIMS) }
        } else {
            LocalVectorProjector.project(text, FALLBACK_DIMS)
        }
    }

    private suspend fun embedWithOnnx(text: String): FloatArray = mutex.withLock {
        val ortEnv = env ?: OrtEnvironment.getEnvironment().also { env = it }
        val ortSession = session ?: run {
            val opts = OrtSession.SessionOptions().apply {
                setIntraOpNumThreads(2)
            }
            ortEnv.createSession(modelFile.absolutePath, opts).also { session = it }
        }
        val tokenVocab = vocab ?: loadVocab().also { vocab = it }

        val tokenIds = tokenize(text, tokenVocab, maxLen = 128)
        val attentionMask = LongArray(tokenIds.size) { 1L }
        val tokenTypeIds = LongArray(tokenIds.size) { 0L }
        val shape = longArrayOf(1L, tokenIds.size.toLong())

        OnnxTensor.createTensor(ortEnv, LongBuffer.wrap(tokenIds), shape).use { idsTensor ->
            OnnxTensor.createTensor(ortEnv, LongBuffer.wrap(attentionMask), shape).use { maskTensor ->
                OnnxTensor.createTensor(ortEnv, LongBuffer.wrap(tokenTypeIds), shape).use { typeTensor ->
                    val inputs = buildMap {
                        if ("input_ids" in ortSession.inputNames) put("input_ids", idsTensor)
                        if ("attention_mask" in ortSession.inputNames) put("attention_mask", maskTensor)
                        if ("token_type_ids" in ortSession.inputNames) put("token_type_ids", typeTensor)
                    }
                    ortSession.run(inputs).use { results ->
                        @Suppress("UNCHECKED_CAST")
                        val output = results[0].value as Array<Array<FloatArray>>
                        val tokenEmbeddings = output[0]
                        val hiddenSize = tokenEmbeddings[0].size
                        val pooled = FloatArray(hiddenSize)
                        for (tokenVec in tokenEmbeddings) {
                            for (i in 0 until hiddenSize) {
                                pooled[i] += tokenVec[i]
                            }
                        }
                        val count = tokenEmbeddings.size.coerceAtLeast(1).toFloat()
                        for (i in 0 until hiddenSize) {
                            pooled[i] /= count
                        }
                        return@withLock VectorCodec.normalize(pooled)
                    }
                }
            }
        }
    }

    override fun unload() {
        runCatching { session?.close() }
        session = null
        vocab = null
    }

    private fun loadVocab(): Map<String, Int> {
        val map = HashMap<String, Int>(32000)
        vocabFile.bufferedReader().useLines { lines ->
            lines.forEachIndexed { index, token ->
                map[token.trim()] = index
            }
        }
        return map
    }

    private fun tokenize(text: String, vocab: Map<String, Int>, maxLen: Int): LongArray {
        val clsId = (vocab["[CLS]"] ?: 101).toLong()
        val sepId = (vocab["[SEP]"] ?: 102).toLong()
        val unkId = (vocab["[UNK]"] ?: 100).toLong()

        val words = text.lowercase()
            .replace(Regex("[^a-z0-9\\s]"), " ")
            .split(Regex("\\s+"))
            .filter { it.isNotBlank() }

        val ids = ArrayList<Long>(maxLen)
        ids.add(clsId)
        for (word in words) {
            if (ids.size >= maxLen - 1) break
            ids.add((vocab[word] ?: unkId.toInt()).toLong())
        }
        ids.add(sepId)
        return ids.toLongArray()
    }

    companion object {
        private const val FALLBACK_DIMS = 128
    }
}

/**
 * Deterministic, zero-dependency local semantic projector using word + character trigram hashing.
 */
object LocalVectorProjector {
    fun project(text: String, dims: Int = 128): FloatArray {
        val vec = FloatArray(dims)
        val tokens = text.lowercase()
            .replace(Regex("[^a-z0-9\\s]"), " ")
            .split(Regex("\\s+"))
            .filter { it.length >= 2 }

        for (token in tokens) {
            addFeature(vec, token, weight = 1.5f)
            if (token.length >= 4) {
                for (i in 0..token.length - 3) {
                    addFeature(vec, token.substring(i, i + 3), weight = 0.6f)
                }
            }
        }
        return VectorCodec.normalize(vec)
    }

    private fun addFeature(vec: FloatArray, feature: String, weight: Float) {
        val hash = feature.hashCode()
        val idx = (hash and 0x7FFFFFFF) % vec.size
        val sign = if ((hash ushr 31) == 0) 1f else -1f
        vec[idx] += sign * weight
    }
}
