package com.smartsnap.app.data

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import com.smartsnap.app.ai.EmbedderFactory
import com.smartsnap.app.ai.EmbeddingCache
import com.smartsnap.app.ai.MobileClipOrtEmbedder
import com.smartsnap.app.ai.ModelFamily
import com.smartsnap.app.ai.ModelProfile
import java.io.File

class SampleGalleryViewModelFactory(
    private val context: Context
) : ViewModelProvider.Factory {

    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        if (modelClass.isAssignableFrom(SampleGalleryViewModel::class.java)) {
            val appContext = context.applicationContext
            val dataSource = SampleDatasetDataSource(appContext)
            val searchEngine = SampleSearchEngine()

            val modelDir = File(
                appContext.getExternalFilesDir(null) ?: appContext.filesDir,
                MobileClipOrtEmbedder.DEFAULT_MODEL_DIR_NAME,
            )
            val mobileClipProfile = ModelProfile.MobileClip()
            val embedderFactory = EmbedderFactory(
                providers = mapOf(
                    ModelFamily.MOBILE_CLIP to { profile ->
                        MobileClipOrtEmbedder(profile = profile, modelDir = modelDir)
                    },
                ),
            )
            val embedder = embedderFactory.create(mobileClipProfile)
            val embeddingCache = EmbeddingCache(
                cacheFile = File(appContext.filesDir, EMBEDDING_CACHE_FILENAME),
                modelId = mobileClipProfile.id,
                embeddingDim = mobileClipProfile.metadata.expectedEmbeddingDim,
            )

            val repository = SampleGalleryRepository(
                dataSource = dataSource,
                searchEngine = searchEngine,
                embedder = embedder,
                embeddingCache = embeddingCache,
                bitmapLoader = { photo -> dataSource.loadBitmap(photo) },
            )

            return SampleGalleryViewModel(repository) as T
        }

        throw IllegalArgumentException("Unknown ViewModel class")
    }

    companion object {
        private const val EMBEDDING_CACHE_FILENAME: String = "mobileclip_s0_embeddings.bin"
    }
}
