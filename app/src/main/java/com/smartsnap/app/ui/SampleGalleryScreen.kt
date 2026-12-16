
package com.smartsnap.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.smartsnap.app.data.SampleGalleryViewModel
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.FilterChip
import androidx.compose.foundation.layout.Row

@Composable
fun SampleGalleryScreen(
    viewModel: SampleGalleryViewModel,
    modifier: Modifier = Modifier
) {
    val photos by viewModel.photos.collectAsState()
    val isLoading by viewModel.isLoading.collectAsState()
    val error by viewModel.error.collectAsState()

    var query by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf<String?>(null) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            text = "Sample Gallery",
            style = MaterialTheme.typography.headlineSmall
        )

        OutlinedTextField(
            value = query,
           onValueChange = {
    query = it
    viewModel.searchPhotos(it, selectedCategory)
},
            modifier = Modifier.fillMaxWidth(),
            label = { Text("Search photos...") },
            singleLine = true
        )
        Row(
    modifier = Modifier
        .fillMaxWidth()
        .horizontalScroll(rememberScrollState()),
    horizontalArrangement = Arrangement.spacedBy(8.dp)
) {
    val categories = listOf(
        "All", "People", "Animals", "Vehicles", "Nature", "Food"
    )

    categories.forEach { category ->
        FilterChip(
            selected = if (category == "All") {
                selectedCategory == null
            } else {
                selectedCategory == category
            },
            onClick = {
                selectedCategory = if (category == "All") {
                    null
                } else {
                    category
                }
                viewModel.searchPhotos(query, selectedCategory)
            },
            label = { Text(category) }
        )
    }
}

        if (isLoading) {
            CircularProgressIndicator()
        }

        error?.let {
            Text(
                text = it,
                color = MaterialTheme.colorScheme.error
            )
        }

        if (!isLoading && photos.isEmpty() && error == null) {
            Text("No photos found.")
        }

        LazyColumn(
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(
                items = photos,
                key = { it.id }
            ) { photo ->
                SamplePhotoCard(photo = photo)
            }
        }
    }
}
