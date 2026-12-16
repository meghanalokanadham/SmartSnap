package com.smartsnap.app.data

data class SamplePhoto(
    val id: String,
    val filename: String,
    val category: String,
    val description: String,
    val tags: List<String>,
    val license: String,
    val creator: String,
    val sourceRef: String
)
