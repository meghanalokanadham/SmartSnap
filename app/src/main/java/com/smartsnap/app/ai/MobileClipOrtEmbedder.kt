package com.smartsnap.app.ai

import ai.onnxruntime.OnnxJavaType
import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import ai.onnxruntime.TensorInfo
import android.graphics.Bitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.nio.FloatBuffer
import java.nio.IntBuffer
import java.nio.LongBuffer

/**
 * ONNX Runtime implementation of [ImageTextEmbedder] for MobileCLIP-S0 (FP32).
 *
 * Expects these three files inside [modelDir] on device storage (kept out of GitHub):
 * - [IMAGE_ENCODER_FILENAME] (`image_encoder_fp32.ort`)
 * - [TEXT_ENCODER_FILENAME] (`text_encoder_fp32.ort`)
 * - [TOKENIZER_FILENAME] (`bpe_simple_vocab_16e6.txt.gz`)
 */
class MobileClipOrtEmbedder(
    override val profile: ModelProfile,
    private val modelDir: File,
) : ImageTextEmbedder {

    private val imageModelFile = File(modelDir, IMAGE_ENCODER_FILENAME)
    private val textModelFile = File(modelDir, TEXT_ENCODER_FILENAME)
    private val tokenizerFile = File(modelDir, TOKENIZER_FILENAME)

    private val lock = Any()

    @Volatile
    private var ortEnv: OrtEnvironment? = null

    @Volatile
    private var imageSession: OrtSession? = null

    @Volatile
    private var textSession: OrtSession? = null

    @Volatile
    private var tokenizer: ClipTokenizer? = null

    @Volatile
    private var closed: Boolean = false

    override val isReady: Boolean
        get() = !closed &&
            imageModelFile.isFile &&
            textModelFile.isFile &&
            tokenizerFile.isFile

    override suspend fun encodeImage(bitmap: Bitmap): FloatArray = withContext(Dispatchers.Default) {
        ensureLoaded()
        val env = checkNotNull(ortEnv) { "ONNX Runtime environment is not initialized." }
        val session = checkNotNull(imageSession) { "Image encoder session is not initialized." }

        val inputName = session.inputNames.firstOrNull()
            ?: throw IllegalStateException("Image encoder has no input tensors.")
        val outputName = session.outputNames.firstOrNull()
            ?: throw IllegalStateException("Image encoder has no output tensors.")

        val pixelData = ImagePreprocessor.preprocess(bitmap)
        OnnxTensor.createTensor(
            env,
            FloatBuffer.wrap(pixelData),
            ImagePreprocessor.INPUT_SHAPE,
        ).use { inputTensor ->
            session.run(mapOf(inputName to inputTensor), setOf(outputName)).use { results ->
                val rawEmbedding = extractEmbedding(results.get(0).value)
                CosineSimilarity.l2Normalize(rawEmbedding)
            }
        }
    }

    override suspend fun encodeText(query: String): FloatArray = withContext(Dispatchers.Default) {
        ensureLoaded()
        val env = checkNotNull(ortEnv) { "ONNX Runtime environment is not initialized." }
        val session = checkNotNull(textSession) { "Text encoder session is not initialized." }
        val clipTokenizer = checkNotNull(tokenizer) { "CLIP tokenizer is not initialized." }

        val inputName = session.inputNames.firstOrNull()
            ?: throw IllegalStateException("Text encoder has no input tensors.")
        val outputName = session.outputNames.firstOrNull()
            ?: throw IllegalStateException("Text encoder has no output tensors.")

        val contextLength = profile.metadata.expectedTextMaxLength.takeIf { it >= 2 }
            ?: ClipTokenizer.CONTEXT_LENGTH
        val tokenIds = clipTokenizer.tokenize(query, contextLength)
        val inputShape = longArrayOf(1L, tokenIds.size.toLong())

        val inputInfo = session.inputInfo[inputName]?.info as? TensorInfo
        val useInt32 = inputInfo?.type == OnnxJavaType.INT32

        val inputTensor = if (useInt32) {
            val intIds = IntArray(tokenIds.size) { i -> tokenIds[i].toInt() }
            OnnxTensor.createTensor(env, IntBuffer.wrap(intIds), inputShape)
        } else {
            OnnxTensor.createTensor(env, LongBuffer.wrap(tokenIds), inputShape)
        }

        inputTensor.use { tensor ->
            session.run(mapOf(inputName to tensor), setOf(outputName)).use { results ->
                val rawEmbedding = extractEmbedding(results.get(0).value)
                CosineSimilarity.l2Normalize(rawEmbedding)
            }
        }
    }

    private fun ensureLoaded() {
        check(!closed) { "MobileClipOrtEmbedder has been closed." }
        if (imageSession != null && textSession != null && tokenizer != null) return

        synchronized(lock) {
            check(!closed) { "MobileClipOrtEmbedder has been closed." }
            if (imageSession != null && textSession != null && tokenizer != null) return

            val missing = buildList {
                if (!imageModelFile.isFile) add(IMAGE_ENCODER_FILENAME)
                if (!textModelFile.isFile) add(TEXT_ENCODER_FILENAME)
                if (!tokenizerFile.isFile) add(TOKENIZER_FILENAME)
            }
            if (missing.isNotEmpty()) {
                throw IllegalStateException(
                    "Missing MobileCLIP-S0 files in ${modelDir.absolutePath}: ${missing.joinToString(", ")}",
                )
            }

            val env = ortEnv ?: OrtEnvironment.getEnvironment().also { ortEnv = it }
            val sessionOptions = OrtSession.SessionOptions().apply {
                setOptimizationLevel(OrtSession.SessionOptions.OptLevel.ALL_OPT)
            }

            try {
                if (imageSession == null) {
                    imageSession = env.createSession(imageModelFile.absolutePath, sessionOptions)
                }
                if (textSession == null) {
                    textSession = env.createSession(textModelFile.absolutePath, sessionOptions)
                }
                if (tokenizer == null) {
                    tokenizer = FileInputStream(tokenizerFile).use { stream ->
                        ClipTokenizer.fromGzipStream(stream)
                    }
                }
            } finally {
                sessionOptions.close()
            }
        }
    }

    private fun extractEmbedding(outputValue: Any?): FloatArray {
        return when (outputValue) {
            is FloatArray -> outputValue
            is Array<*> -> {
                val firstRow = outputValue.firstOrNull() as? FloatArray
                    ?: throw IllegalStateException(
                        "Unexpected nested ONNX output type: ${outputValue.firstOrNull()?.javaClass?.name}",
                    )
                firstRow
            }
            else -> throw IllegalStateException(
                "Unexpected ONNX output type: ${outputValue?.javaClass?.name}",
            )
        }
    }

    override fun close() {
        synchronized(lock) {
            closed = true
            runCatching { imageSession?.close() }
            runCatching { textSession?.close() }
            imageSession = null
            textSession = null
            tokenizer = null
        }
    }

    companion object {
        const val DEFAULT_MODEL_DIR_NAME: String = "SmartSnapModels"
        const val IMAGE_ENCODER_FILENAME: String = "image_encoder_fp32.ort"
        const val TEXT_ENCODER_FILENAME: String = "text_encoder_fp32.ort"
        const val TOKENIZER_FILENAME: String = "bpe_simple_vocab_16e6.txt.gz"
    }
}
