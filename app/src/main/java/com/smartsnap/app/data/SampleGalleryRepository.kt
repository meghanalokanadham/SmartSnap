
package com.smartsnap.app.data

class SampleGalleryRepository(
    private val dataSource: SampleDatasetDataSource,
    private val searchEngine: SampleSearchEngine
) {
    suspend fun getPhotos(): List<SamplePhoto> {
        return dataSource.loadPhotos()
    }

    suspend fun searchPhotos(
        query: String,
        category: String? = null
    ): List<SamplePhoto> {
        val photos = dataSource.loadPhotos()
        return searchEngine.search(photos, query, category)
    }
}
