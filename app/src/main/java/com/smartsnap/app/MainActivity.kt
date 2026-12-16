package com.smartsnap.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.smartsnap.app.ai.ModelProfile
import com.smartsnap.app.ui.theme.SmartSnapTheme
import androidx.lifecycle.ViewModelProvider
import com.smartsnap.app.data.SampleGalleryViewModel
import com.smartsnap.app.data.SampleGalleryViewModelFactory
import com.smartsnap.app.ui.SampleGalleryScreen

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
            SampleGalleryScreen(viewModel = galleryViewModel)
        }
    }
}


@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun Phase2ScaffoldScreen(
    profiles: List<ModelProfile>,
    modifier: Modifier = Modifier,
) {
    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            TopAppBar(
                title = { Text(text = "SmartSnap") },
            )
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 16.dp, vertical = 12.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = "Phase 2 Build & AI Profile Scaffold",
                style = MaterialTheme.typography.titleMedium,
            )
            Text(
                text = "Privacy-first on-device gallery search. Full UI implementation follows after Phase 2 verification.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            profiles.forEach { profile ->
                ModelProfileCard(profile = profile)
            }
        }
    }
}

@Composable
private fun ModelProfileCard(
    profile: ModelProfile,
    modifier: Modifier = Modifier,
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant,
        ),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                text = profile.displayName,
                style = MaterialTheme.typography.titleSmall,
            )
            Text(
                text = "Profile ID: ${profile.id} | Status: ${profile.metadata.verificationStatus}",
                style = MaterialTheme.typography.bodySmall,
            )
            Text(
                text = "Expected dim: ${profile.metadata.expectedEmbeddingDim}d | Tokenizer: ${profile.metadata.tokenizerType}",
                style = MaterialTheme.typography.bodySmall,
            )
            Text(
                text = "License: ${profile.metadata.licenseIdentifier}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun Phase2ScaffoldPreview() {
    SmartSnapTheme {
        Phase2ScaffoldScreen(profiles = ModelProfile.availableProfiles())
    }
}
