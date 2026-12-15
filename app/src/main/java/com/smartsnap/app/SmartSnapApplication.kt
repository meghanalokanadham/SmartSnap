package com.smartsnap.app

import android.app.Application
import com.smartsnap.app.ai.EmbedderFactory
import com.smartsnap.app.ai.ImageTextEmbedder
import com.smartsnap.app.ai.ModelProfile

/**
 * Application entry point managing SmartSnap's pluggable AI profile configuration.
 */
class SmartSnapApplication : Application() {
    val embedderFactory: EmbedderFactory = EmbedderFactory()

    var activeProfile: ModelProfile = ModelProfile.SigLip2()
        private set

    fun selectProfile(profile: ModelProfile): ImageTextEmbedder {
        activeProfile = profile
        return embedderFactory.create(profile)
    }
}
