package com.cairn.emergency.ai

import java.util.Locale

private val explicitHttpStatus = Regex(
    """(?:"code"\s*:\s*|\b(?:http(?: status)?|status code)\s*[:=]?\s*)([45][0-9]{2})\b""",
)

internal fun firebaseFailureSummary(error: Throwable): String {
    val messages = generateSequence(error) { it.cause }.take(5)
        .joinToString("\n") { it.message.orEmpty().take(4_096) }.lowercase(Locale.ROOT)
    val httpStatus = explicitHttpStatus.find(messages)?.groupValues?.get(1)
    val reason = when {
        "app check" in messages || "appcheck" in messages || "attestation" in messages -> "APP_CHECK"
        "api_key_service_blocked" in messages ||
            ("firebasevertexai.googleapis.com" in messages && "blocked" in messages) -> "API_KEY_SERVICE_BLOCKED"
        "android client application" in messages && "blocked" in messages -> "ANDROID_KEY_RESTRICTION"
        "genai config not found" in messages || "gemini developer api is not enabled" in messages -> "BACKEND_NOT_CONFIGURED"
        "model" in messages && messages.containsAny("not found", "does not have access", "not supported for", "does not exist") ->
            "MODEL_UNAVAILABLE"
        messages.containsAny("thinkinglevel", "thinking_level", "thinking level", "thinkingconfig", "thinking config") ->
            "THINKING_CONFIGURATION"
        messages.containsAny("api key not valid", "api_key_invalid", "invalid api key") -> "INVALID_API_KEY"
        messages.containsAny("caller does not have permission", "permission_denied", "permission denied") -> "PERMISSION_DENIED"
        messages.containsAny("quota", "resource_exhausted", "rate limit") -> "QUOTA_OR_RATE_LIMIT"
        messages.containsAny("unsupported user location", "user location is not supported", "not available in your country") ->
            "LOCATION_UNSUPPORTED"
        messages.containsAny("invalid_argument", "invalid argument", "bad request") -> "INVALID_ARGUMENT"
        messages.containsAny("overloaded", "service unavailable", "backend error", "internal error", "temporarily unavailable") ->
            "SERVER_UNAVAILABLE"
        "unexpected response" in messages -> "UNEXPECTED_RESPONSE"
        else -> null
    }

    // Only fixed labels, exception names and numeric HTTP status are safe to share from Logcat.
    return listOfNotNull(error.javaClass.simpleName, reason, httpStatus?.let { "HTTP $it" }).joinToString(" | ")
}

private fun String.containsAny(vararg phrases: String): Boolean = phrases.any { it in this }
