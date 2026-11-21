package com.cairn.emergency.ai

import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ValidatedInferenceTest {
    @Test
    fun fallsBackToLocalAfterCloudTimesOut() = runBlocking {
        val attempted = mutableListOf<Engine>()
        val failures = mutableListOf<Pair<Engine, InferenceFailure>>()
        val result = validatedInference("prompt", true, { 100 }, { engine, _ ->
            attempted += engine
            if (engine == Engine.CLOUD) awaitCancellation()
            RoutedAnswer("1", engine)
        }, String::toIntOrNull, { engine, failure, _ -> failures += engine to failure })

        assertEquals(listOf(Engine.CLOUD, Engine.LOCAL), attempted)
        assertEquals(listOf(Engine.CLOUD to InferenceFailure.Timeout), failures)
        assertEquals(1 to Engine.LOCAL, result)
    }

    @Test
    fun failsClosedWhenLocalIsUnavailableAndCloudIsDisallowed() = runBlocking {
        val attempted = mutableListOf<Engine>()
        val result = validatedInference("prompt", false, { 500 }, { engine, _ ->
            attempted += engine
            null
        }, String::toIntOrNull)

        assertEquals(listOf(Engine.LOCAL), attempted)
        assertNull(result)
    }

    @Test
    fun rejectsInvalidPayloadAndUnverifiedEngine() = runBlocking {
        val failures = mutableListOf<Pair<Engine, InferenceFailure>>()
        val result = validatedInference("prompt", true, { 500 }, { engine, _ ->
            when (engine) {
                Engine.CLOUD -> RoutedAnswer("2", null)
                Engine.LOCAL -> RoutedAnswer("This text is not a number.", engine)
            }
        }, String::toIntOrNull, { engine, failure, _ -> failures += engine to failure })

        assertNull(result)
        assertEquals(
            listOf(Engine.CLOUD to InferenceFailure.UnconfirmedSource, Engine.LOCAL to InferenceFailure.InvalidOutput),
            failures,
        )
    }

    @Test
    fun returnsVerifiedCloudWithoutCallingLocal() = runBlocking {
        val attempted = mutableListOf<Engine>()
        val result = validatedInference("prompt", true, { 500 }, { engine, prompt ->
            attempted += engine
            assertEquals("prompt", prompt)
            RoutedAnswer("2", engine)
        }, String::toIntOrNull)

        assertEquals(listOf(Engine.CLOUD), attempted)
        assertEquals(2 to Engine.CLOUD, result)
    }

    @Test
    fun cloudUsesItsOwnTimeoutInsteadOfTheShorterLocalTimeout() = runBlocking {
        val attempted = mutableListOf<Engine>()
        val result = validatedInference(
            prompt = "prompt",
            preferCloud = true,
            timeoutMs = { if (it == Engine.CLOUD) 1_000 else 25 },
            run = { engine, _ ->
                attempted += engine
                delay(80)
                RoutedAnswer("2", engine)
            },
            validate = String::toIntOrNull,
        )

        assertEquals(listOf(Engine.CLOUD), attempted)
        assertEquals(2 to Engine.CLOUD, result)
    }

    @Test
    fun propagatesParentCancellationWithoutAttemptingFallback() = runBlocking {
        val attempted = mutableListOf<Engine>()
        var timedOut = false
        try {
            withTimeout(50) {
                validatedInference("prompt", true, { 5_000 }, { engine, _ ->
                    attempted += engine
                    withTimeout(5_000) { awaitCancellation() }
                }, String::toIntOrNull)
            }
        } catch (_: TimeoutCancellationException) {
            timedOut = true
        }

        assertTrue(timedOut)
        assertEquals(listOf(Engine.CLOUD), attempted)
    }
}
