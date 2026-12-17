package com.smartsnap.app.data

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

class SampleGalleryViewModel(
    private val repository: SampleGalleryRepository
) : ViewModel() {

    private val _photos = MutableStateFlow<List<SamplePhoto>>(emptyList())
    val photos: StateFlow<List<SamplePhoto>> = _photos.asStateFlow()

    private val _isLoading = MutableStateFlow(false)
    val isLoading: StateFlow<Boolean> = _isLoading.asStateFlow()

    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error.asStateFlow()

    private val _isSemanticSearchActive = MutableStateFlow(false)
    val isSemanticSearchActive: StateFlow<Boolean> = _isSemanticSearchActive.asStateFlow()

    private val _indexingStatus = MutableStateFlow<String?>(null)
    val indexingStatus: StateFlow<String?> = _indexingStatus.asStateFlow()

    fun loadPhotos() {
        viewModelScope.launch {
            _isLoading.value = true
            _error.value = null

            try {
                _photos.value = repository.getPhotos()
            } catch (exception: Exception) {
                _error.value = exception.message ?: "Unable to load photos"
            } finally {
                _isLoading.value = false
            }

            indexEmbeddingsIfReady()
        }
    }

    fun searchPhotos(query: String, category: String? = null) {
        viewModelScope.launch {
            _isLoading.value = true
            _error.value = null

            try {
                _photos.value = repository.searchPhotos(query, category)
            } catch (exception: Exception) {
                _error.value = exception.message ?: "Search failed"
            } finally {
                _isLoading.value = false
            }
        }
    }

    private fun indexEmbeddingsIfReady() {
        if (!repository.isSemanticSearchReady) {
            _isSemanticSearchActive.value = false
            _indexingStatus.value = null
            return
        }

        viewModelScope.launch {
            try {
                val indexedCount = repository.ensureEmbeddingsIndexed { indexed, total ->
                    _indexingStatus.value = "Indexing AI search ($indexed/$total)..."
                }
                _isSemanticSearchActive.value = indexedCount > 0
            } catch (_: Exception) {
                _isSemanticSearchActive.value = false
            } finally {
                _indexingStatus.value = null
            }
        }
    }
}
