package com.example

import com.example.data.DEFAULT_SIMILARITY_THRESHOLD
import com.example.data.FaceEntity
import com.example.data.FloatArrayConverter
import com.example.ml.FaceRecognizerHelper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.sqrt

class FaceRecognitionMathTest {

    @Test
    fun floatArrayConverter_roundTripsExactValues() {
        val converter = FloatArrayConverter()
        val original = floatArrayOf(0.123f, -0.987f, 0.0f, 1.0f, -0.456f)
        val bytes = converter.fromFloatArray(original)
        val restored = converter.toFloatArray(bytes)

        assertNotNull(restored)
        assertEquals(original.size, restored!!.size)
        for (i in original.indices) {
            assertEquals(original[i], restored[i], 1e-6f)
        }
    }

    @Test
    fun l2Normalize_producesUnitLengthVector() {
        val normalized = FaceRecognizerHelper.l2Normalize(floatArrayOf(3f, 4f))
        val norm = sqrt(normalized[0] * normalized[0] + normalized[1] * normalized[1])
        assertEquals(1.0f, norm, 1e-5f)
    }

    @Test
    fun averageEmbeddings_producesNormalizedCentroid() {
        val s1 = FaceRecognizerHelper.l2Normalize(floatArrayOf(1f, 0.1f, 0f, 0f))
        val s2 = FaceRecognizerHelper.l2Normalize(floatArrayOf(1f, -0.1f, 0f, 0f))
        val avg = FaceRecognizerHelper.averageEmbeddings(listOf(s1, s2))
        assertNotNull(avg)
        assertEquals(4, avg!!.size)
        assertTrue(avg[0] > 0.99f)
        assertEquals(0f, avg[1], 1e-4f)
        val norm = sqrt(avg.sumOf { (it * it).toDouble() }).toFloat()
        assertEquals(1.0f, norm, 1e-5f)
    }

    @Test
    fun cosineSimilarity_identifiesMatchAboveDefaultThresholdAndRejectsDifferentFace() {
        val alice = FaceEntity(
            id = 1L,
            name = "Alice",
            embedding = FaceRecognizerHelper.l2Normalize(floatArrayOf(1f, 0f, 0f, 0f))
        )
        val bob = FaceEntity(
            id = 2L,
            name = "Bob",
            embedding = FaceRecognizerHelper.l2Normalize(floatArrayOf(0f, 1f, 0f, 0f))
        )
        // Same person with slight lighting/angle variance (~0.75 cosine similarity)
        val queryNearAlice = FaceRecognizerHelper.l2Normalize(floatArrayOf(0.75f, 0.66f, 0f, 0f))

        val matched = FaceRecognizerHelper.findBestMatch(
            embedding = queryNearAlice,
            enrolledFaces = listOf(alice, bob),
            threshold = DEFAULT_SIMILARITY_THRESHOLD
        )
        assertNotNull(matched)
        assertEquals("Alice", matched!!.face.name)
        assertTrue(matched.similarity >= DEFAULT_SIMILARITY_THRESHOLD)
        assertTrue(matched.distance < 0.9f)

        val rejected = FaceRecognizerHelper.findBestMatch(
            embedding = FaceRecognizerHelper.l2Normalize(floatArrayOf(0f, 0f, 1f, 0f)),
            enrolledFaces = listOf(alice, bob),
            threshold = DEFAULT_SIMILARITY_THRESHOLD
        )
        assertNull(rejected)
    }

    @Test
    fun findBestMatch_skipsMismatchedEmbeddingDimensionsSafely() {
        val old128 = FaceEntity(id = 1L, name = "Old", embedding = FloatArray(128) { 0.1f })
        val current = FaceEntity(
            id = 2L,
            name = "Current",
            embedding = FaceRecognizerHelper.l2Normalize(floatArrayOf(1f, 0f, 0f, 0f))
        )
        val matched = FaceRecognizerHelper.findBestMatch(
            embedding = FaceRecognizerHelper.l2Normalize(floatArrayOf(1f, 0f, 0f, 0f)),
            enrolledFaces = listOf(old128, current),
            threshold = DEFAULT_SIMILARITY_THRESHOLD
        )
        assertNotNull(matched)
        assertEquals("Current", matched!!.face.name)
    }
}
