package com.smartsnap.app.data

class SampleSearchEngine {

    fun search(
        photos: List<SamplePhoto>,
        query: String,
        selectedCategory: String? = null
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
}
