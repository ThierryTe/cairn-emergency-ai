package com.cairn.emergency.ai

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeoutOrNull

internal enum class InferenceFailure {
    Unavailable, UnconfirmedSource, InvalidOutput, Timeout, SdkError,
}

private data class InferenceAttempt<T>(
    val value: T? = null,
    val failure: InferenceFailure? = null,
)

internal suspend fun <T : Any> validatedInference(
    prompt: String,
    preferCloud: Boolean,
    timeoutMs: (Engine) -> Long,
    run: suspend (Engine, String) -> RoutedAnswer?,
    validate: (String) -> T?,
    onFailure: (Engine, InferenceFailure, Exception?) -> Unit = { _, _, _ -> },
): Pair<T, Engine>? {
    for (engine in inferenceEngines(preferCloud)) {
        val attempt = try {
            withTimeoutOrNull(timeoutMs(engine)) {
                val answer = run(engine, prompt)
                when {
                    answer == null -> InferenceAttempt(failure = InferenceFailure.Unavailable)
                    answer.engine != engine -> InferenceAttempt(failure = InferenceFailure.UnconfirmedSource)
                    else -> validate(answer.text)?.let { InferenceAttempt(value = it) }
                        ?: InferenceAttempt(failure = InferenceFailure.InvalidOutput)
                }
            }
        } catch (_: TimeoutCancellationException) {
            // Let an individual model's shorter timeout fall through to the next route.
            currentCoroutineContext().ensureActive()
            null
        } catch (error: Exception) {
            if (error is CancellationException) throw error
            onFailure(engine, InferenceFailure.SdkError, error)
            continue
        }
        attempt?.value?.let { return it to engine }
        onFailure(engine, attempt?.failure ?: InferenceFailure.Timeout, null)
    }
    return null
}
