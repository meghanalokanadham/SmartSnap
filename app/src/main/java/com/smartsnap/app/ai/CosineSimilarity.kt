package com.smartsnap.app.ai

import kotlin.math.sqrt

/**
 * Vector math utilities for comparing 512-dim MobileCLIP-S0 embeddings.
 */
object CosineSimilarity {

    /**
     * Returns an L2-normalized copy of [vector] so dot products equal cosine similarity.
     * Returns a zero-filled copy if the vector norm is 0.
     */
    fun l2Normalize(vector: FloatArray): FloatArray {
        var sumSquares = 0.0
        for (value in vector) {
            sumSquares += value * value
        }
        val norm = sqrt(sumSquares)
        if (norm == 0.0) return FloatArray(vector.size)

        val invNorm = (1.0 / norm).toFloat()
        return FloatArray(vector.size) { i -> vector[i] * invNorm }
    }

    /**
     * Computes cosine similarity between [a] and [b] in [-1f, 1f].
     * Returns 0f if either vector has zero norm.
     */
    fun score(a: FloatArray, b: FloatArray): Float {
        require(a.size == b.size) {
            "Embedding dimensions must match: ${a.size} vs ${b.size}"
        }
        var dot = 0.0
        var normA = 0.0
        var normB = 0.0
        for (i in a.indices) {
            val va = a[i]
            val vb = b[i]
            dot += va * vb
            normA += va * va
            normB += vb * vb
        }
        if (normA == 0.0 || normB == 0.0) return 0f
        return (dot / (sqrt(normA) * sqrt(normB))).toFloat()
    }
}
