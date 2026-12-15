package com.smartsnap.app.ai

import android.graphics.Bitmap

/**
 * Resolves an [ImageTextEmbedder] implementation for the selected [ModelProfile].
 *
 * In Phase 2, no large model binaries are bundled yet; custom runtime providers can be
 * registered per [ModelFamily], and unconfigured profiles resolve to a safe
 * [UnverifiedModelPlaceholderEmbedder].
 */
class EmbedderFactory(
    private val providers: Map<ModelFamily, (ModelProfile) -> ImageTextEmbedder> = emptyMap(),
) {
    fun create(profile: ModelProfile): ImageTextEmbedder {
        val provider = providers[profile.family]
        return provider?.invoke(profile) ?: UnverifiedModelPlaceholderEmbedder(profile)
    }
}

/**
 * Safe placeholder embedder returned while model compatibility, licensing,
 * and binary integration are pending.
 */
class UnverifiedModelPlaceholderEmbedder(
    override val profile: ModelProfile,
) : ImageTextEmbedder {
    override val isReady: Boolean = false

    override suspend fun encodeImage(bitmap: Bitmap): FloatArray {
        throw IllegalStateException(
            "Model profile '${profile.id}' is not loaded (${profile.metadata.verificationStatus}). " +
                "Model verification and runtime integration are deferred to a later phase.",
        )
    }

    override suspend fun encodeText(query: String): FloatArray {
        throw IllegalStateException(
            "Model profile '${profile.id}' is not loaded (${profile.metadata.verificationStatus}). " +
                "Model verification and runtime integration are deferred to a later phase.",
        )
    }

    override fun close() = Unit
}
