package com.smartsnap.app.ai

/**
 * Supported dual-encoder vision-language model families for SmartSnap.
 */
enum class ModelFamily {
    SIGLIP_2,
    MOBILE_CLIP,
}

/**
 * Expected text tokenization scheme for a given model profile.
 * Values remain subject to verification against the final exported model artifact.
 */
enum class TokenizerType {
    SENTENCE_PIECE,
    CLIP_BPE,
}

/**
 * Tracks whether a profile's architecture, dimensions, tokenizer contract,
 * and licensing terms have been verified against the target model binary.
 */
enum class VerificationStatus {
    PENDING_VERIFICATION,
    VERIFIED,
}

/**
 * Descriptive metadata for a vision-language embedding profile.
 *
 * Dimensions, tokenizer details, and licensing fields are treated as preliminary
 * metadata that must be verified against the exact exported model weights before
 * enabling on-device inference.
 */
data class ModelMetadata(
    val expectedEmbeddingDim: Int,
    val expectedImageInputSize: Int,
    val expectedTextMaxLength: Int,
    val tokenizerType: TokenizerType,
    val licenseIdentifier: String,
    val verificationStatus: VerificationStatus = VerificationStatus.PENDING_VERIFICATION,
    val verificationNotes: String,
)

/**
 * Pluggable AI profile configuration separating SigLIP 2 and MobileCLIP.
 *
 * No model binaries are bundled or downloaded in Phase 2; profiles carry
 * configuration and metadata pending compatibility and license verification.
 */
sealed interface ModelProfile {
    val id: String
    val displayName: String
    val family: ModelFamily
    val metadata: ModelMetadata
    val visionModelAssetName: String
    val textModelAssetName: String

    data class SigLip2(
        override val id: String = DEFAULT_ID,
        override val displayName: String = "SigLIP 2 (Base Patch16-224)",
        override val visionModelAssetName: String = "models/siglip2_vision.tflite",
        override val textModelAssetName: String = "models/siglip2_text.tflite",
        val tokenizerAssetName: String = "models/siglip2_spiece.model",
        override val metadata: ModelMetadata = ModelMetadata(
            expectedEmbeddingDim = 768,
            expectedImageInputSize = 224,
            expectedTextMaxLength = 64,
            tokenizerType = TokenizerType.SENTENCE_PIECE,
            licenseIdentifier = "Apache-2.0 (pending binary check)",
            verificationStatus = VerificationStatus.PENDING_VERIFICATION,
            verificationNotes = "Verify exported tensor shapes, SentencePiece vocab, and Apache-2.0 compliance before bundling.",
        ),
    ) : ModelProfile {
        override val family: ModelFamily = ModelFamily.SIGLIP_2

        companion object {
            const val DEFAULT_ID = "siglip2-base-224"
        }
    }

    data class MobileClip(
        override val id: String = DEFAULT_ID,
        override val displayName: String = "MobileCLIP (S0 / MobileCLIP2)",
        override val visionModelAssetName: String = "models/mobileclip_vision.tflite",
        override val textModelAssetName: String = "models/mobileclip_text.tflite",
        val vocabAssetName: String = "models/clip_bpe_vocab.json",
        val mergesAssetName: String = "models/clip_bpe_merges.txt",
        override val metadata: ModelMetadata = ModelMetadata(
            expectedEmbeddingDim = 512,
            expectedImageInputSize = 224,
            expectedTextMaxLength = 77,
            tokenizerType = TokenizerType.CLIP_BPE,
            licenseIdentifier = "apple-amlr (pending distribution check)",
            verificationStatus = VerificationStatus.PENDING_VERIFICATION,
            verificationNotes = "Verify input resolution (224 vs 256), BPE vocab/merges, and non-commercial apple-amlr license scope before bundling.",
        ),
    ) : ModelProfile {
        override val family: ModelFamily = ModelFamily.MOBILE_CLIP

        companion object {
            const val DEFAULT_ID = "mobileclip-s0"
        }
    }

    companion object {
        fun availableProfiles(): List<ModelProfile> = listOf(
            SigLip2(),
            MobileClip(),
        )
    }
}
