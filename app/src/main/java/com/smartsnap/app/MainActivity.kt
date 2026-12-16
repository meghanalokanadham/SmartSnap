
package com.smartsnap.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.lifecycle.ViewModelProvider
import com.smartsnap.app.data.SampleGalleryViewModel
import com.smartsnap.app.data.SampleGalleryViewModelFactory
import com.smartsnap.app.ui.SampleGalleryScreen
import com.smartsnap.app.ui.theme.SmartSnapTheme

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val galleryViewModel = ViewModelProvider(
            this,
            SampleGalleryViewModelFactory(applicationContext)
        )[SampleGalleryViewModel::class.java]

        galleryViewModel.loadPhotos()

        setContent {
            SmartSnapTheme {
                SampleGalleryScreen(
                    viewModel = galleryViewModel
                )
            }
        }
    }
}
