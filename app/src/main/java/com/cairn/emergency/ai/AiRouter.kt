package com.cairn.emergency.ai

import android.util.Log
import com.cairn.emergency.BuildConfig
import com.google.firebase.FirebaseApp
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
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeout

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
            val model = FirebaseAI.getInstance(FirebaseApp.getInstance(), GenerativeBackend.googleAI())
                .generativeModel(
                    modelName = CloudModel,
                    onDeviceConfig = OnDeviceConfig(mode = InferenceMode.ONLY_ON_DEVICE),
                )
            if (model.onDeviceExtension?.checkStatus() != OnDeviceModelStatus.AVAILABLE) return@withTimeout null
            AiRouter(model)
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
