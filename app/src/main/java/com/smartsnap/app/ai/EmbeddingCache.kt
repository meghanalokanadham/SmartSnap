package com.smartsnap.app.ai

import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream

/**
 * Compact binary disk cache for image embeddings keyed by photo ID.
 * Keeps 100 x 512 FP32 embeddings in ~205 KB with zero external dependencies.
 */
class EmbeddingCache(
    private val cacheFile: File,
    private val modelId: String,
    private val embeddingDim: Int,
) {
    fun load(): Map<String, FloatArray> {
        if (!cacheFile.isFile) return emptyMap()

        return runCatching {
            DataInputStream(BufferedInputStream(FileInputStream(cacheFile))).use { input ->
                val magic = input.readInt()
                if (magic != MAGIC_HEADER) return emptyMap()

                val cachedModelId = input.readUTF()
                val cachedDim = input.readInt()
                if (cachedModelId != modelId || cachedDim != embeddingDim) return emptyMap()

                val count = input.readInt()
                val result = LinkedHashMap<String, FloatArray>(count)
                for (i in 0 until count) {
                    val key = input.readUTF()
                    val vector = FloatArray(cachedDim) { input.readFloat() }
                    result[key] = vector
                }
                result
            }
        }.getOrDefault(emptyMap())
    }

    fun save(embeddings: Map<String, FloatArray>) {
        cacheFile.parentFile?.mkdirs()
        val tempFile = File(cacheFile.parentFile, "${cacheFile.name}.tmp")

        DataOutputStream(BufferedOutputStream(FileOutputStream(tempFile))).use { output ->
            output.writeInt(MAGIC_HEADER)
            output.writeUTF(modelId)
            output.writeInt(embeddingDim)
            output.writeInt(embeddings.size)
            for ((key, vector) in embeddings) {
                require(vector.size == embeddingDim) {
                    "Expected embedding dim $embeddingDim for '$key', got ${vector.size}"
                }
                output.writeUTF(key)
                for (value in vector) {
                    output.writeFloat(value)
                }
            }
        }

        if (cacheFile.exists() && !cacheFile.delete()) {
            tempFile.delete()
            return
        }
        tempFile.renameTo(cacheFile)
    }

    companion object {
        private const val MAGIC_HEADER: Int = 0x53534D43 // "SSMC" (SmartSnap MobileCLIP Cache)
    }
}
