package com.smartsnap.app.data

import android.graphics.Bitmap
import com.smartsnap.app.ai.EmbeddingCache
import com.smartsnap.app.ai.ImageTextEmbedder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class SampleGalleryRepository(
    private val dataSource: SampleDatasetDataSource,
    private val searchEngine: SampleSearchEngine,
    private val embedder: ImageTextEmbedder? = null,
    private val embeddingCache: EmbeddingCache? = null,
    private val bitmapLoader: ((SamplePhoto) -> Bitmap?)? = null,
) {
    private val cacheLock = Any()

    @Volatile
    private var cachedEmbeddings: Map<String, FloatArray>? = null

    val isSemanticSearchReady: Boolean
        get() = embedder?.isReady == true && bitmapLoader != null

    suspend fun getPhotos(): List<SamplePhoto> {
        return dataSource.loadPhotos()
    }

    /**
     * Ensures all referenced sample photos have cached MobileCLIP-S0 embeddings.
     * Returns the number of indexed photos, or 0 if model files are not yet available on device.
     */
    suspend fun ensureEmbeddingsIndexed(
        onProgress: ((indexed: Int, total: Int) -> Unit)? = null,
    ): Int = withContext(Dispatchers.Default) {
        val activeEmbedder = embedder ?: return@withContext 0
        val loader = bitmapLoader ?: return@withContext 0
        if (!activeEmbedder.isReady) return@withContext 0

        val photos = dataSource.loadPhotos()
        val embeddings = LinkedHashMap(loadOrGetCachedEmbeddings())
        var updated = false
        var completed = 0

        for (photo in photos) {
            if (!embeddings.containsKey(photo.id)) {
                val bitmap = loader(photo)
                if (bitmap != null) {
                    try {
                        embeddings[photo.id] = activeEmbedder.encodeImage(bitmap)
                        updated = true
                    } finally {
                        if (!bitmap.isRecycled) {
                            bitmap.recycle()
                        }
                    }
                }
            }
            completed++
            onProgress?.invoke(completed, photos.size)
        }

        if (updated) {
            embeddingCache?.save(embeddings)
        }
        synchronized(cacheLock) {
            cachedEmbeddings = embeddings
        }
        embeddings.size
    }

    suspend fun searchPhotos(
        query: String,
        category: String? = null,
    ): List<SamplePhoto> {
        val photos = dataSource.loadPhotos()
        if (query.isBlank()) {
            return searchEngine.search(photos, query, category)
        }

        val activeEmbedder = embedder
        val embeddings = loadOrGetCachedEmbeddings()

        if (activeEmbedder != null && activeEmbedder.isReady && embeddings.isNotEmpty()) {
            val semanticResults = runCatching {
                val queryEmbedding = activeEmbedder.encodeText(query)
                searchEngine.searchSemantic(
                    photos = photos,
                    queryEmbedding = queryEmbedding,
                    imageEmbeddings = embeddings,
                    selectedCategory = category,
                ).map { it.photo }
            }.getOrNull()

            if (semanticResults != null) {
                return semanticResults
            }
        }

        // Safe fallback to keyword search if model files are absent or embeddings aren't indexed yet.
        return searchEngine.search(photos, query, category)
    }

    private fun loadOrGetCachedEmbeddings(): Map<String, FloatArray> {
        cachedEmbeddings?.let { return it }
        synchronized(cacheLock) {
            cachedEmbeddings?.let { return it }
            val loaded = embeddingCache?.load().orEmpty()
            cachedEmbeddings = loaded
            return loaded
        }
    }
}
