# Cairn prompts

The authoritative prompt files are bundled at [app/src/main/assets/prompts](../app/src/main/assets/prompts). The Assistant accepts `assistant-v1.txt` or `assistant-v2.txt`. Household extraction uses `household-v1.txt`.

Remote Config selects a bundled version using the allowlist in [AiRuntimePolicy.kt](../app/src/main/java/com/cairn/emergency/ai/AiRuntimePolicy.kt). A misspelled or unsupported version falls back to the shipped default. Run the [evaluation](../eval/README.md) before promoting any prompt change.
