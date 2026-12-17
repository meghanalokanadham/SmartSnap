package com.smartsnap.app.data

import com.smartsnap.app.ai.CosineSimilarity

data class ScoredPhoto(
    val photo: SamplePhoto,
    val score: Float,
)

class SampleSearchEngine {

    fun search(
        photos: List<SamplePhoto>,
        query: String,
        selectedCategory: String? = null,
    ): List<SamplePhoto> {

        val filtered = photos.filter { photo ->
            selectedCategory == null ||
                photo.category.equals(selectedCategory, ignoreCase = true)
        }

        if (query.isBlank()) return filtered

        val words = query.lowercase()
            .split(Regex("\\s+"))
            .filter { it.isNotBlank() }

        val rankedPhotos = mutableListOf<Pair<SamplePhoto, Int>>()

        for (photo in filtered) {
            val tags = photo.tags.map { it.lowercase() }
            val category = photo.category.lowercase()
            val description = photo.description.lowercase()

            var score = 0

            for (word in words) {
                score += when {
                    tags.any { it == word } -> 3
                    category == word -> 3
                    tags.any { it.contains(word) } -> 2
                    description.contains(word) -> 1
                    else -> 0
                }
            }

            if (score > 0) {
                rankedPhotos.add(Pair(photo, score))
            }
        }

        return rankedPhotos
            .sortedByDescending { it.second }
            .map { it.first }
    }

    /**
     * Ranks photos by cosine similarity between [queryEmbedding] and precomputed [imageEmbeddings].
     *
     * MobileCLIP-S0 text-image cosine scores typically sit around 0.18–0.35 for matches,
     * so [minSimilarity] defaults to 0.15f and can be tuned once tested on device.
     */
    fun searchSemantic(
        photos: List<SamplePhoto>,
        queryEmbedding: FloatArray,
        imageEmbeddings: Map<String, FloatArray>,
        selectedCategory: String? = null,
        minSimilarity: Float = DEFAULT_MIN_SIMILARITY,
    ): List<ScoredPhoto> {
        val filtered = photos.filter { photo ->
            selectedCategory == null ||
                photo.category.equals(selectedCategory, ignoreCase = true)
        }

        return filtered
            .mapNotNull { photo ->
                val embedding = imageEmbeddings[photo.id] ?: return@mapNotNull null
                if (embedding.size != queryEmbedding.size) return@mapNotNull null
                val similarity = CosineSimilarity.score(queryEmbedding, embedding)
                if (similarity >= minSimilarity) ScoredPhoto(photo, similarity) else null
            }
            .sortedByDescending { it.score }
    }

    companion object {
        const val DEFAULT_MIN_SIMILARITY: Float = 0.15f
    }
}
