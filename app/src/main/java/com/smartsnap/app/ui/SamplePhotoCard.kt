
package com.smartsnap.app.ui

import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.unit.dp
import com.smartsnap.app.data.SamplePhoto
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.compose.ui.graphics.ImageBitmap
@Composable
fun SamplePhotoCard(photo: SamplePhoto) {

    val context = LocalContext.current

   val image by produceState<ImageBitmap?>(
        initialValue = null,
        key1 = photo.filename
    ) {
        value = withContext(Dispatchers.IO) {
            runCatching {
                context.assets
                    .open("sample_dataset/images/${photo.filename}")
                    .use { BitmapFactory.decodeStream(it) }
                    ?.asImageBitmap()
            }.getOrNull()
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(12.dp)
    ) {
        if (image != null) {
            Image(
                bitmap = image!!,
                contentDescription = photo.description,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(180.dp),
                contentScale = ContentScale.Crop
            )
        } else {
            CircularProgressIndicator()
        }

        Spacer(modifier = Modifier.height(8.dp))

        Text(
            text = photo.category,
            style = MaterialTheme.typography.titleMedium
        )

        Text(photo.description)

        Text(
            text = "Tags: ${photo.tags.joinToString(", ")}",
            style = MaterialTheme.typography.bodySmall
        )
    }
}
