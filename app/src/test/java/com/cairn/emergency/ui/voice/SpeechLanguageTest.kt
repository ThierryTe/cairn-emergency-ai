package com.cairn.emergency.ui.voice

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SpeechLanguageTest {
    @Test
    fun sendsRegionalTagsWhenOnlyDifferentDeviceLanguagesAreSelected() {
        assertEquals("fr-FR", speechLanguageTag("fr", listOf("en-US")))
        assertEquals("es-ES", speechLanguageTag("es", listOf("fr-FR")))
        assertEquals("en-US", speechLanguageTag("en", emptyList()))
    }

    @Test
    fun preservesExplicitRegionAndUsesSameLanguageDevicePreference() {
        assertEquals("fr-CA", speechLanguageTag("fr-CA", listOf("fr-FR")))
        assertEquals("fr-CA", speechLanguageTag("fr", listOf("en-US", "fr_CA")))
    }

    @Test
    fun matchesOnlyTheRequestedLanguageAdvertisedByAndroid() {
        assertEquals("fr-FR", supportedSpeechTag("fr-FR", listOf("en-US", "fr-CA", "fr_FR")))
        assertEquals("fr-CA", supportedSpeechTag("fr-FR", listOf("en-US", "fr", "fr-CA")))
        assertEquals("fr-FR", supportedSpeechTag("fr-FR", listOf("fr")))
        assertNull(supportedSpeechTag("fr-FR", listOf("en-US", "en-GB")))
    }

    @Test
    fun dialectDifferencesAndMissingDetectionDoNotBlockTranscription() {
        assertTrue(reportsDifferentSpeechLanguage("fr-FR", "en-US"))
        assertFalse(reportsDifferentSpeechLanguage("fr-FR", "fr_CA"))
        assertFalse(reportsDifferentSpeechLanguage("fr-FR", null))
        assertFalse(reportsDifferentSpeechLanguage("fr-FR", "und"))
    }
}
