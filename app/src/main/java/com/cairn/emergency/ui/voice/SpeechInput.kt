package com.cairn.emergency.ui.voice

import android.Manifest
import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Resources
import android.os.Build
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognitionSupport
import android.speech.RecognitionSupportCallback
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.util.Log
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.cairn.emergency.BuildConfig
import com.cairn.emergency.R
import kotlinx.coroutines.Job
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

internal enum class SpeechMode { PreferDevice, DeviceOnly, System }

internal class SpeechInput(private val context: Context, private val onTranscript: (String) -> Unit) {
    private var recognizer: SpeechRecognizer? = null
    private val scope = MainScope()
    private var timeout: Job? = null
    var active by mutableStateOf(false)
        private set
    var status by mutableStateOf<Int?>(null)
        private set

    fun supportsDeviceRecognition() =
        Build.VERSION.SDK_INT >= 31 && SpeechRecognizer.isOnDeviceRecognitionAvailable(context)

    fun start(languageTag: String, mode: SpeechMode, openPhoneDictation: ((Intent) -> Unit)? = null) {
        val deviceLocales = Resources.getSystem().configuration.locales
        val requested = speechLanguageTag(languageTag, (0 until deviceLocales.size()).map { deviceLocales[it].toLanguageTag() })
        val local = mode != SpeechMode.System && supportsDeviceRecognition()
        fun unavailable(@StringRes message: Int) {
            cancel(message)
            if (mode == SpeechMode.System) openPhoneDictation?.invoke(dictationIntent(requested))
        }
        if (!local && mode == SpeechMode.DeviceOnly) {
            status = R.string.voice_sos_local_unavailable
            return
        }
        if (!local && !SpeechRecognizer.isRecognitionAvailable(context)) {
            if (BuildConfig.DEBUG) Log.d("CairnVoice", "Phone recognition service not available")
            unavailable(R.string.voice_unavailable)
            return
        }
        fun languageUnavailable() {
            if (local && mode == SpeechMode.PreferDevice && SpeechRecognizer.isRecognitionAvailable(context)) {
                start(languageTag, SpeechMode.System)
            } else {
                unavailable(if (local) R.string.voice_device_language_unavailable else R.string.voice_language_unavailable)
            }
        }
        cancel()
        active = true
        status = if (local) R.string.voice_starting else R.string.voice_network_notice
        try {
            val current = if (local && Build.VERSION.SDK_INT >= 31) {
                SpeechRecognizer.createOnDeviceSpeechRecognizer(context)
            } else {
                SpeechRecognizer.createSpeechRecognizer(context)
            }
            recognizer = current
            val intent = dictationIntent(requested)
            fun beginListening() {
                try {
                    if (Build.VERSION.SDK_INT >= 34) intent.putExtra(RecognizerIntent.EXTRA_ENABLE_LANGUAGE_DETECTION, true)
                    if (BuildConfig.DEBUG) {
                        val tag = intent.getStringExtra(RecognizerIntent.EXTRA_LANGUAGE)
                        Log.d("CairnVoice", "Starting dictation language=$tag service=${if (local) "device" else "phone"}")
                    }
                    current.startListening(intent)
                } catch (_: RuntimeException) {
                    unavailable(R.string.voice_unavailable)
                }
            }
            var detectedLanguage: String? = null
            var readyForSpeech = false
            current.setRecognitionListener(object : RecognitionListener {
                override fun onReadyForSpeech(params: Bundle?) {
                    if (recognizer === current) {
                        readyForSpeech = true
                        status = if (local) R.string.voice_listening else R.string.voice_network_notice
                    }
                }
                override fun onLanguageDetection(results: Bundle) {
                    if (Build.VERSION.SDK_INT >= 34 && recognizer === current &&
                        results.getInt(SpeechRecognizer.LANGUAGE_DETECTION_CONFIDENCE_LEVEL) ==
                        SpeechRecognizer.LANGUAGE_DETECTION_CONFIDENCE_LEVEL_HIGHLY_CONFIDENT
                    ) {
                        detectedLanguage = results.getString(SpeechRecognizer.DETECTED_LANGUAGE)
                    }
                }
                override fun onResults(results: Bundle?) {
                    if (recognizer !== current) return
                    if (reportsDifferentSpeechLanguage(requested, detectedLanguage)) {
                        if (BuildConfig.DEBUG) Log.d("CairnVoice", "Detected a language different from $requested")
                        cancel(R.string.voice_language_mismatch)
                        return
                    }
                    acceptTranscript(results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION))
                }
                override fun onError(error: Int) {
                    if (recognizer !== current) return
                    if (BuildConfig.DEBUG) Log.d("CairnVoice", "Recognizer error=$error local=$local ready=$readyForSpeech")
                    when {
                        !readyForSpeech && isLanguageError(error) -> languageUnavailable()
                        !readyForSpeech && !local && isServiceError(error) -> unavailable(errorMessage(error))
                        else -> cancel(errorMessage(error))
                    }
                }
                override fun onBeginningOfSpeech() = Unit
                override fun onRmsChanged(rmsdB: Float) = Unit
                override fun onBufferReceived(buffer: ByteArray?) = Unit
                override fun onEndOfSpeech() = Unit
                override fun onPartialResults(partialResults: Bundle?) = Unit
                override fun onEvent(eventType: Int, params: Bundle?) = Unit
            })
            timeout = scope.launch {
                delay(35_000)
                if (recognizer === current) cancel(R.string.voice_no_match)
            }
            if (Build.VERSION.SDK_INT >= 33) {
                current.checkRecognitionSupport(intent, ContextCompat.getMainExecutor(context), object : RecognitionSupportCallback {
                    override fun onSupportResult(support: RecognitionSupport) {
                        if (recognizer !== current) return
                        val installed = support.installedOnDeviceLanguages
                        val online = support.onlineLanguages
                        val known = installed + support.supportedOnDeviceLanguages + support.pendingOnDeviceLanguages + online
                        val available = if (local) installed else installed + online
                        val matching = supportedSpeechTag(requested, available)
                        matching?.let { intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE, it) }
                        if (matching != null || known.isEmpty()) beginListening() else languageUnavailable()
                    }
                    override fun onError(error: Int) {
                        if (recognizer !== current) return
                        if (isLanguageError(error)) languageUnavailable()
                        else beginListening()
                    }
                })
            } else {
                beginListening()
            }
        } catch (_: RuntimeException) {
            unavailable(R.string.voice_unavailable)
        }
    }

    fun acceptTranscript(candidates: List<String>?) {
        val transcript = candidates?.firstOrNull()?.trim().orEmpty()
        cancel(if (transcript.isEmpty()) R.string.voice_no_match else R.string.voice_review)
        if (transcript.isNotEmpty()) onTranscript(transcript)
    }

    private fun isLanguageError(error: Int) = error == SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED ||
        error == SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE

    private fun isServiceError(error: Int) = when (error) {
        SpeechRecognizer.ERROR_CLIENT, SpeechRecognizer.ERROR_SERVER, SpeechRecognizer.ERROR_SERVER_DISCONNECTED -> true
        else -> false
    }

    private fun errorMessage(error: Int) = when (error) {
        SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> R.string.voice_denied
        SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED, SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE -> R.string.voice_language_unavailable
        SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT, SpeechRecognizer.ERROR_SERVER_DISCONNECTED -> R.string.voice_network_error
        SpeechRecognizer.ERROR_NO_MATCH, SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> R.string.voice_no_match
        else -> R.string.voice_unavailable
    }

    fun cancel(@StringRes message: Int? = null) {
        timeout?.cancel()
        timeout = null
        val previous = recognizer
        recognizer = null
        previous?.destroy()
        active = false
        status = message
    }

    fun close() {
        cancel()
        scope.cancel()
    }
}

private fun dictationIntent(languageTag: String) = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
    putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
    putExtra(RecognizerIntent.EXTRA_LANGUAGE, languageTag)
    putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
}

@Composable
internal fun rememberSpeechInput(
    lifecycle: Lifecycle,
    languageTag: String,
    mode: SpeechMode = SpeechMode.PreferDevice,
    onTranscript: (String) -> Unit,
): Pair<SpeechInput, () -> Unit> {
    val context = LocalContext.current
    val transcript by rememberUpdatedState(onTranscript)
    val input = remember(context, languageTag) { SpeechInput(context) { transcript(it) } }
    val phoneDictation = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        when (result.resultCode) {
            Activity.RESULT_OK -> input.acceptTranscript(result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS))
            Activity.RESULT_CANCELED -> input.cancel(R.string.voice_cancelled)
            RecognizerIntent.RESULT_NO_MATCH -> input.cancel(R.string.voice_no_match)
            RecognizerIntent.RESULT_NETWORK_ERROR -> input.cancel(R.string.voice_network_error)
            else -> input.cancel(R.string.voice_phone_unavailable)
        }
    }
    fun start() {
        input.start(languageTag, mode) openDictation@{ intent ->
            if (!lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) return@openDictation
            try {
                if (BuildConfig.DEBUG) Log.d("CairnVoice", "Opening Android dictation activity")
                input.cancel()
                phoneDictation.launch(intent)
            } catch (_: ActivityNotFoundException) {
                input.cancel(R.string.voice_phone_unavailable)
            } catch (_: SecurityException) {
                input.cancel(R.string.voice_phone_unavailable)
            }
        }
    }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (!granted) input.cancel(R.string.voice_denied)
        else if (lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) start()
    }
    DisposableEffect(lifecycle, input) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP && input.active) input.cancel(R.string.voice_cancelled)
        }
        lifecycle.addObserver(observer)
        onDispose {
            lifecycle.removeObserver(observer)
            input.close()
        }
    }

    return input to {
        when {
            input.active -> input.cancel(R.string.voice_cancelled)
            mode == SpeechMode.DeviceOnly && !input.supportsDeviceRecognition() -> input.cancel(R.string.voice_sos_local_unavailable)
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED -> start()
            else -> launcher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }
}
