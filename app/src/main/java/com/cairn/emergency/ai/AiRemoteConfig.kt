package com.cairn.emergency.ai

import android.util.Log
import com.cairn.emergency.BuildConfig
import com.google.android.gms.tasks.Tasks
import com.google.firebase.FirebaseApp
import com.google.firebase.remoteconfig.FirebaseRemoteConfig
import com.google.firebase.remoteconfig.FirebaseRemoteConfigSettings
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

internal object AiRemoteConfig {
    private val settings = MutableStateFlow(AiRuntimePolicy.Defaults)
    val policy = settings.asStateFlow()

    fun initialize(app: FirebaseApp) {
        val remote = FirebaseRemoteConfig.getInstance(app)
        val minimumFetchInterval = if (BuildConfig.DEBUG) 60L else 43_200L
        val clientSettings = FirebaseRemoteConfigSettings.Builder()
            .setMinimumFetchIntervalInSeconds(minimumFetchInterval)
            .build()

        Tasks.whenAllComplete(
            remote.ensureInitialized(),
            remote.setDefaultsAsync(AiRuntimePolicy.remoteDefaults),
            remote.setConfigSettingsAsync(clientSettings),
        ).addOnCompleteListener {
            // The activated cache is usable offline. The shipped policy applies before it loads.
            settings.value = AiRuntimePolicy.fromValues(remote::getString)
            remote.fetchAndActivate()
                .addOnSuccessListener { settings.value = AiRuntimePolicy.fromValues(remote::getString) }
                .addOnFailureListener { Log.d("CairnAi", "Remote Config unavailable; retaining current settings") }
        }
    }
}
