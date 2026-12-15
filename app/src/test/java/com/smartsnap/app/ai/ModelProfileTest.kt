package com.smartsnap.app.ai

import android.graphics.Bitmap
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ModelProfileTest {

    @Test
    fun `available profiles expose SigLIP 2 and MobileCLIP separately`() {
        val profiles = ModelProfile.availableProfiles()

        assertEquals(2, profiles.size)
        assertTrue(profiles.any { it is ModelProfile.SigLip2 })
        assertTrue(profiles.any { it is ModelProfile.MobileClip })

        val sigLip = profiles.filterIsInstance<ModelProfile.SigLip2>().single()
        val mobileClip = profiles.filterIsInstance<ModelProfile.MobileClip>().single()

        assertNotEquals(sigLip.id, mobileClip.id)
        assertEquals(ModelFamily.SIGLIP_2, sigLip.family)
        assertEquals(ModelFamily.MOBILE_CLIP, mobileClip.family)
    }

    @Test
    fun `model metadata defaults to pending verification before binary integration`() {
        val sigLip = ModelProfile.SigLip2()
        val mobileClip = ModelProfile.MobileClip()

        assertEquals(VerificationStatus.PENDING_VERIFICATION, sigLip.metadata.verificationStatus)
        assertEquals(VerificationStatus.PENDING_VERIFICATION, mobileClip.metadata.verificationStatus)
        assertEquals(TokenizerType.SENTENCE_PIECE, sigLip.metadata.tokenizerType)
        assertEquals(TokenizerType.CLIP_BPE, mobileClip.metadata.tokenizerType)
    }

    @Test
    fun `profiles remain independently configurable`() {
        val customSigLip = ModelProfile.SigLip2(
            id = "siglip2-custom",
            metadata = ModelProfile.SigLip2().metadata.copy(
                expectedEmbeddingDim = 1024,
                verificationStatus = VerificationStatus.VERIFIED,
            ),
        )
        val defaultMobileClip = ModelProfile.MobileClip()

        assertEquals("siglip2-custom", customSigLip.id)
        assertEquals(1024, customSigLip.metadata.expectedEmbeddingDim)
        assertEquals(VerificationStatus.VERIFIED, customSigLip.metadata.verificationStatus)
        assertEquals(512, defaultMobileClip.metadata.expectedEmbeddingDim)
        assertEquals(VerificationStatus.PENDING_VERIFICATION, defaultMobileClip.metadata.verificationStatus)
    }

    @Test
    fun `factory returns unloaded placeholder when no runtime provider is registered`() {
        val factory = EmbedderFactory()
        val sigLipEmbedder = factory.create(ModelProfile.SigLip2())
        val mobileClipEmbedder = factory.create(ModelProfile.MobileClip())

        assertFalse(sigLipEmbedder.isReady)
        assertFalse(mobileClipEmbedder.isReady)
        assertEquals(ModelFamily.SIGLIP_2, sigLipEmbedder.profile.family)
        assertEquals(ModelFamily.MOBILE_CLIP, mobileClipEmbedder.profile.family)
    }

    @Test
    fun `factory dispatches to registered pluggable provider per model family`() {
        val factory = EmbedderFactory(
            providers = mapOf(
                ModelFamily.MOBILE_CLIP to { profile -> FakeReadyEmbedder(profile) },
            ),
        )

        val sigLipEmbedder = factory.create(ModelProfile.SigLip2())
        val mobileClipEmbedder = factory.create(ModelProfile.MobileClip())

        assertFalse(sigLipEmbedder.isReady)
        assertTrue(mobileClipEmbedder.isReady)
    }

    private class FakeReadyEmbedder(
        override val profile: ModelProfile,
    ) : ImageTextEmbedder {
        override val isReady: Boolean = true
        override suspend fun encodeImage(bitmap: Bitmap): FloatArray = floatArrayOf()
        override suspend fun encodeText(query: String): FloatArray = floatArrayOf()
        override fun close() = Unit
    }
}
