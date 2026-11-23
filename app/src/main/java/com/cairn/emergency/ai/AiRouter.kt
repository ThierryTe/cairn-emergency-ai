package com.cairn.emergency.ai

import android.util.Log
import com.cairn.emergency.BuildConfig
import com.google.firebase.FirebaseApp
import com.google.firebase.ai.DownloadStatus
import com.google.firebase.ai.FirebaseAI
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.InferenceMode
import com.google.firebase.ai.InferenceSource
import com.google.firebase.ai.OnDeviceConfig
import com.google.firebase.ai.OnDeviceModelStatus
import com.google.firebase.ai.type.GenerativeBackend
import com.google.firebase.ai.type.PublicPreviewAPI
import com.google.firebase.appcheck.FirebaseAppCheck
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull

internal enum class LocalModelPreparation { Ready, Unavailable, Downloading, NeedsConnection }

@OptIn(PublicPreviewAPI::class)
class AiRouter(private val model: GenerativeModel) {
    suspend fun generate(prompt: String): RoutedAnswer = withTimeout(30_000) {
        val response = model.generateContent(prompt)
        val engine = when (response.inferenceSource) {
            InferenceSource.ON_DEVICE -> Engine.LOCAL
            InferenceSource.IN_CLOUD -> Engine.CLOUD
            else -> null
        }
        RoutedAnswer(response.text.orEmpty(), engine)
    }

    companion object {
        private const val CloudModel = "gemini-3.5-flash-lite"

        private val localModel by lazy {
            FirebaseAI.getInstance(FirebaseApp.getInstance(), GenerativeBackend.googleAI())
                .generativeModel(
                    modelName = CloudModel,
                    onDeviceConfig = OnDeviceConfig(mode = InferenceMode.ONLY_ON_DEVICE),
                )
        }

        private val cloudRouter by lazy {
            AiRouter(
                FirebaseAI.getInstance(FirebaseApp.getInstance(), GenerativeBackend.googleAI())
                    .generativeModel(
                        modelName = CloudModel,
                        onDeviceConfig = OnDeviceConfig(mode = InferenceMode.ONLY_IN_CLOUD),
                    ),
            )
        }

        private suspend fun generateInCloud(input: String): RoutedAnswer {
            if (BuildConfig.DEBUG) Log.d("CairnAi", "CLOUD: Waiting for App Check")
            val appCheck = FirebaseAppCheck.getInstance(FirebaseApp.getInstance())
            suspendCancellableCoroutine<Unit> { continuation ->
                appCheck.getAppCheckToken(false).addOnCompleteListener { task ->
                    if (task.isSuccessful) {
                        continuation.resume(Unit)
                    } else {
                        continuation.resumeWithException(IllegalStateException("App Check token unavailable", task.exception))
                    }
                }
            }
            if (BuildConfig.DEBUG) Log.d("CairnAi", "CLOUD: App Check token ready; requesting $CloudModel")
            return cloudRouter.generate(input)
        }

        suspend fun createLocal(): AiRouter? = withTimeout(5_000) {
            if (checkLocalStatus() == OnDeviceModelStatus.AVAILABLE) AiRouter(localModel) else null
        }

        private suspend fun checkLocalStatus(): OnDeviceModelStatus {
            val status = localModel.onDeviceExtension?.checkStatus() ?: OnDeviceModelStatus.UNAVAILABLE
            if (BuildConfig.DEBUG) Log.d("CairnAi", "LOCAL: Model status $status")
            return status
        }

        internal suspend fun prepareLocalModel(
            online: Boolean,
            onDownloadStarted: () -> Unit,
        ): LocalModelPreparation {
            val extension = localModel.onDeviceExtension ?: return LocalModelPreparation.Unavailable
            when (checkNotNull(withTimeoutOrNull(5_000) { checkLocalStatus() })) {
                OnDeviceModelStatus.DOWNLOADABLE -> {
                    if (!online) return LocalModelPreparation.NeedsConnection
                    onDownloadStarted()
                    val result = extension.download().first { event ->
                        event == DownloadStatus.DownloadCompleted || event is DownloadStatus.DownloadFailed
                    }
                    if (result is DownloadStatus.DownloadFailed) throw result.exception
                }
                OnDeviceModelStatus.DOWNLOADING -> return LocalModelPreparation.Downloading
                OnDeviceModelStatus.AVAILABLE -> Unit
                else -> return LocalModelPreparation.Unavailable
            }
            if (BuildConfig.DEBUG) {
                try {
                    val name = withTimeoutOrNull(3_000) { extension.getModelName() }
                    if (!name.isNullOrBlank()) Log.d("CairnAi", "LOCAL: Model ready ($name)")
                } catch (error: Exception) {
                    if (error is CancellationException) throw error
                    Log.d("CairnAi", "LOCAL: Could not read the model name (${firebaseFailureSummary(error)})")
                }
            }
            return LocalModelPreparation.Ready
        }

        internal suspend fun <T : Any> generateValidated(
            prompt: String,
            preferCloud: Boolean,
            settings: AiRuntimePolicy,
            validate: (String) -> T?,
        ): Pair<T, Engine>? = validatedInference(
            prompt = prompt,
            preferCloud = preferCloud && AiRemoteConfig.policy.value.assistantCloudEnabled,
            timeoutMs = settings::assistantTimeoutMs,
            run = { engine, input ->
                Log.d("CairnAi", "Trying $engine (timeout=${settings.assistantTimeoutMs(engine)} ms)")
                when (engine) {
                    Engine.CLOUD -> generateInCloud(input)
                    Engine.LOCAL -> createLocal()?.generate(input)
                }
            },
            validate = validate,
            onFailure = { engine, failure, error ->
                if (BuildConfig.DEBUG) {
                    val detail = if (error == null) "" else " (${firebaseFailureSummary(error)})"
                    Log.d("CairnAi", "$engine: $failure$detail")
                }
            },
        ).also { Log.d("CairnAi", "Validated engine: ${it?.second ?: "none"}") }
    }
}
