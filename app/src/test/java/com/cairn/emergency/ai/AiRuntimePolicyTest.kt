package com.cairn.emergency.ai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class AiRuntimePolicyTest {
    @Test
    fun missingRemoteValuesUseTheShippedPolicy() {
        val actual = AiRuntimePolicy.fromValues { "" }
        assertEquals(8_000L, actual.assistantTimeoutMs(Engine.LOCAL))
        assertEquals(20_000L, actual.assistantTimeoutMs(Engine.CLOUD))
        assertEquals(AiRuntimePolicy.Defaults, actual)
    }

    @Test
    fun acceptsTheCloudSwitchAndBundledPromptVersion() {
        val values = mapOf(
            AiRuntimePolicy.CloudKey to "false",
            AiRuntimePolicy.TimeoutKey to "11000",
            AiRuntimePolicy.CloudTimeoutKey to "23000",
            AiRuntimePolicy.AssistantPromptKey to "v2",
            AiRuntimePolicy.HouseholdPromptKey to "v1",
        )
        val actual = AiRuntimePolicy.fromValues { values[it].orEmpty() }

        assertFalse(actual.assistantCloudEnabled)
        assertEquals(11_000L, actual.assistantTimeoutMs(Engine.LOCAL))
        assertEquals(23_000L, actual.assistantTimeoutMs(Engine.CLOUD))
        assertEquals("prompts/assistant-v2.txt", actual.assistantPromptAsset)
        assertEquals("prompts/household-v1.txt", actual.householdPromptAsset)
    }

    @Test
    fun restrictsTimeoutAndIgnoresUnbundledPrompts() {
        val values = mapOf(
            AiRuntimePolicy.CloudKey to "off",
            AiRuntimePolicy.CloudTimeoutKey to "30000",
            AiRuntimePolicy.AssistantPromptKey to "../other",
            AiRuntimePolicy.HouseholdPromptKey to "v2",
        )
        for (timeout in listOf("0", "4999", "12001", "not a number")) {
            val actual = AiRuntimePolicy.fromValues { key ->
                if (key == AiRuntimePolicy.TimeoutKey) timeout else values[key].orEmpty()
            }
            assertEquals(AiRuntimePolicy.Defaults, actual)
        }
    }
}
