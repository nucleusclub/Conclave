package com.docmind.core.embeddings

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class VectorCodecTest {

    @Test
    fun `round-trips float array through little-endian byte array`() {
        val original = floatArrayOf(0.25f, -0.5f, 0.75f, 1.0f)
        val bytes = VectorCodec.toByteArray(original)
        val decoded = VectorCodec.fromByteArray(bytes)

        assertArrayEquals(original, decoded, 1e-6f)
    }

    @Test
    fun `local vector projector produces higher similarity for related text`() {
        val docVec = LocalVectorProjector.project("Infosys Springboard Cloud Computing Certificate")
        val relatedVec = LocalVectorProjector.project("Infosys cloud computing certificate")
        val unrelatedVec = LocalVectorProjector.project("Medical blood test prescription")

        val simRelated = VectorCodec.cosineSimilarity(docVec, relatedVec)
        val simUnrelated = VectorCodec.cosineSimilarity(docVec, unrelatedVec)

        assertTrue(simRelated > simUnrelated)
        assertEquals(1.0, VectorCodec.cosineSimilarity(docVec, docVec), 1e-4)
    }
}
