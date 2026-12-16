
package com.smartsnap.app.data

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider

class SampleGalleryViewModelFactory(
    private val context: Context
) : ViewModelProvider.Factory {

    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        if (modelClass.isAssignableFrom(SampleGalleryViewModel::class.java)) {
            val dataSource = SampleDatasetDataSource(context)
            val searchEngine = SampleSearchEngine()
            val repository = SampleGalleryRepository(dataSource, searchEngine)

            return SampleGalleryViewModel(repository) as T
        }

        throw IllegalArgumentException("Unknown ViewModel class")
    }
}
