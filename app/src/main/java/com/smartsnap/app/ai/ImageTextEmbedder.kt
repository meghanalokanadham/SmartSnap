package com.smartsnap.app.ai

import android.graphics.Bitmap

/**
 * Common pluggable contract for on-device multimodal image and text embedding.
 *
 * Implementations back a specific [ModelProfile] (e.g., SigLIP 2 or MobileCLIP)
 * without leaking model-specific preprocessing or runtime details to callers.
 */
interface ImageTextEmbedder : AutoCloseable {
    val profile: ModelProfile

    /**
     * Indicates whether verified model artifacts and runtime sessions are loaded.
     */
    val isReady: Boolean

    /**
     * Encodes an image [Bitmap] into an L2-normalized embedding vector in the shared
     * image-text space defined by [profile].
     */
    suspend fun encodeImage(bitmap: Bitmap): FloatArray

    /**
     * Encodes a natural-language [query] into an L2-normalized embedding vector in
     * the shared image-text space defined by [profile].
     */
    suspend fun encodeText(query: String): FloatArray
}
