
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

        return filtered.mapNotNull { photo ->
            val tags = photo.tags.map { it.lowercase() }
            val category = photo.category.lowercase()
            val description = photo.description.lowercase()

            val score = words.sumOf { word ->
                when {
                    tags.any { it == word } -> 3
                    category == word -> 3
                    tags.any { it.contains(word) } -> 2
                    description.contains(word) -> 1
                    else -> 0
                }
            }

            if (score > 0) photo to score else null
        }.sortedByDescending { it.second }
            .map { it.first }
    }
}
