package com.smartsnap.app.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray

class SampleDatasetDataSource(
    private val context: Context
) {
    suspend fun loadPhotos(): List<SamplePhoto> =
        withContext(Dispatchers.IO) {
            val json = context.assets
                .open("sample_dataset/metadata.json")
                .bufferedReader()
                .use { it.readText() }

            val array = JSONArray(json)

            List(array.length()) { index ->
                val item = array.getJSONObject(index)

                val tagsJson = item.getJSONArray("tags")
                val tags = List(tagsJson.length()) {
                    tagsJson.getString(it)
                }

                SamplePhoto(
                    id = item.getString("id"),
                    filename = item.getString("filename"),
                    category = item.getString("category"),
                    description = item.getString("description"),
                    tags = tags,
                    license = item.getString("license"),
                    creator = item.optString("creator"),
                    sourceRef = item.optString("sourceRef")
                )
            }
        }

    fun loadBitmap(photo: SamplePhoto): Bitmap? {
        return runCatching {
            context.assets.open("sample_dataset/${photo.filename}").use { stream ->
                BitmapFactory.decodeStream(stream)
            }
        }.getOrNull()
    }
}
