package com.cairn.emergency.ai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class FirebaseFailureSummaryTest {
    @Test
    fun differentiatesApiRestrictionsAndModelUnavailable() {
        assertEquals(
            "IllegalStateException | API_KEY_SERVICE_BLOCKED | HTTP 403",
            firebaseFailureSummary(IllegalStateException("HTTP 403: Requests to firebasevertexai.googleapis.com are blocked.")),
        )
        assertEquals(
            "IllegalStateException | MODEL_UNAVAILABLE",
            firebaseFailureSummary(IllegalStateException("Model gemini-example was not found or your project does not have access to it.")),
        )
    }

    @Test
    fun reportsThinkingAndPermissionAsDifferentFailures() {
        assertEquals(
            "IllegalStateException | THINKING_CONFIGURATION",
            firebaseFailureSummary(IllegalStateException("Request contains an invalid argument: thinkingLevel not supported.")),
        )
        assertEquals(
            "IllegalStateException | PERMISSION_DENIED",
            firebaseFailureSummary(IllegalStateException("PERMISSION_DENIED: The caller does not have permission.")),
        )
    }

    @Test
    fun checksNestedErrorsWithoutEchoingUserOrProjectData() {
        val secret = "test-sensitive-data"
        val error = IllegalStateException(
            secret,
            IllegalArgumentException("""Unexpected Response: {"error":{"code":403,"message":"Invalid App Check token $secret"}}"""),
        )
        val summary = firebaseFailureSummary(error)

        assertEquals("IllegalStateException | APP_CHECK | HTTP 403", summary)
        assertFalse(summary.contains(secret))
        assertEquals("IllegalStateException", firebaseFailureSummary(IllegalStateException(secret)))
    }
}
