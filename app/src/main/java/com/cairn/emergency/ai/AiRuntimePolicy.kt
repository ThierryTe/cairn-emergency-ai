package com.cairn.emergency.ai

internal data class AiRuntimePolicy(
    val assistantCloudEnabled: Boolean = true,
    val assistantLocalTimeoutMs: Long = 8_000,
    val assistantCloudTimeoutMs: Long = 20_000,
    val assistantPrompt: String = "v1",
    val householdPrompt: String = "v1",
) {
    val assistantPromptAsset get() = "prompts/assistant-$assistantPrompt.txt"
    val householdPromptAsset get() = "prompts/household-$householdPrompt.txt"

    fun assistantTimeoutMs(engine: Engine): Long =
        if (engine == Engine.CLOUD) assistantCloudTimeoutMs else assistantLocalTimeoutMs

    companion object {
        const val CloudKey = "assistant_cloud_enabled"
        const val TimeoutKey = "assistant_timeout_ms"
        const val CloudTimeoutKey = "assistant_cloud_timeout_ms"
        const val AssistantPromptKey = "assistant_prompt_version"
        const val HouseholdPromptKey = "household_prompt_version"

        val Defaults = AiRuntimePolicy()

        val remoteDefaults: Map<String, Any> = mapOf(
            CloudKey to Defaults.assistantCloudEnabled,
            TimeoutKey to Defaults.assistantLocalTimeoutMs,
            CloudTimeoutKey to Defaults.assistantCloudTimeoutMs,
            AssistantPromptKey to Defaults.assistantPrompt,
            HouseholdPromptKey to Defaults.householdPrompt,
        )

        fun fromValues(read: (String) -> String): AiRuntimePolicy = AiRuntimePolicy(
            assistantCloudEnabled = read(CloudKey).toBooleanStrictOrNull() ?: Defaults.assistantCloudEnabled,
            assistantLocalTimeoutMs = read(TimeoutKey).toLongOrNull()?.takeIf { it in 5_000L..12_000L }
                ?: Defaults.assistantLocalTimeoutMs,
            assistantCloudTimeoutMs = read(CloudTimeoutKey).toLongOrNull()?.takeIf { it in 10_000L..25_000L }
                ?: Defaults.assistantCloudTimeoutMs,
            assistantPrompt = read(AssistantPromptKey).takeIf { it == "v1" || it == "v2" } ?: Defaults.assistantPrompt,
            householdPrompt = read(HouseholdPromptKey).takeIf { it == "v1" } ?: Defaults.householdPrompt,
        )
    }
}
