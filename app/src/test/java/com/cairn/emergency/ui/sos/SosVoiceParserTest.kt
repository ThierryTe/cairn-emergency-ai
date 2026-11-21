package com.cairn.emergency.ui.sos

import com.cairn.emergency.feature.assistant.GuideTopic
import com.cairn.emergency.feature.assistant.matchGuide
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test

class SosVoiceParserTest {
    @Test
    fun extractsOnlyReportedFactsFromAnEmergencyDescription() {
        val words = "Cairn, there is flooding in my house. We are three people and my mother cannot walk."
        assertEquals(SosCommand.Describe, parseSosCommand(words))
        assertEquals(SpokenEmergency(SosIncident.Flood, 3, "my mother cannot walk"), interpretEmergency(words))
        assertEquals(SpokenEmergency(SosIncident.HomeFire, 2, "mon père ne peut pas marcher"),
            interpretEmergency("Il y a un incendie. Nous sommes deux personnes et mon père ne peut pas marcher."))
        assertEquals(SpokenEmergency(SosIncident.Flood, 4, "mi madre no puede caminar"),
            interpretEmergency("Hay una inundación. Somos cuatro personas y mi madre no puede caminar."))
    }

    @Test
    fun recognizesCommandsWithPoliteOpenersAndDifferentWording() {
        val cases = mapOf(
            "Hey Cairn, can you open the SOS, please?" to SosCommand.OpenSos,
            "I need emergency help!" to SosCommand.Help,
            "Compose an emergency text for my emergency contact" to SosCommand.Message,
            "Prepare a message for my emergency contact" to SosCommand.Message,
            "Call emergency services now" to SosCommand.Dialer,
            "Appelle les secours maintenant !" to SosCommand.Dialer,
            "Llama a los servicios de emergencia" to SosCommand.Dialer,
            "Pull up my Rescue Card" to SosCommand.RescueCard,
            "¿Dónde estoy?" to SosCommand.Locate,
            "Add my location to the message" to SosCommand.Locate,
            "Share my location" to SosCommand.Locate,
            "Read my coordinates aloud" to SosCommand.ReadLocation,
            "Read the emergency instructions" to SosCommand.ReadGuidance,
            "Read flood instructions" to SosCommand.ReadGuidance,
            "Stop reading" to SosCommand.StopReading,
            "Open offline guidance" to SosCommand.Guidance,
            "What should I do during a flood?" to SosCommand.Guidance,
        )
        cases.forEach { (phrase, expected) -> assertEquals(phrase, expected, parseSosCommand(phrase)) }
    }

    @Test
    fun routesTheSameSosActionsInEnglishFrenchAndSpanish() {
        val commands = mapOf(
            SosCommand.OpenSos to listOf("Open SOS", "Ouvre le SOS", "Abre el SOS"),
            SosCommand.Help to listOf("I need help", "J’ai besoin d’aide", "Necesito ayuda"),
            SosCommand.Message to listOf(
                "Prepare an emergency message for my emergency contact",
                "Prépare un message d’urgence pour mon contact d’urgence",
                "Prepara un mensaje de emergencia para mi contacto de emergencia",
            ),
            SosCommand.Dialer to listOf("Call emergency services", "Appelle les secours", "Llama a emergencias"),
            SosCommand.RescueCard to listOf("Show my Rescue Card", "Montre ma fiche de secours", "Muestra mi tarjeta de rescate"),
            SosCommand.Locate to listOf("Add my location to the message", "Ajoute ma position au message", "Añade mi ubicación al mensaje"),
            SosCommand.ReadLocation to listOf("Read my location", "Lis ma position", "Lee mi ubicación"),
            SosCommand.Guidance to listOf("Open offline guidance", "Ouvre les consignes hors ligne", "Abre la guía sin conexión"),
            SosCommand.ReadGuidance to listOf(
                "Read the emergency instructions during a flood",
                "Lis les consignes d’urgence pour une inondation",
                "Lee las instrucciones para una inundación",
            ),
            SosCommand.StopReading to listOf("Stop reading", "Arrête la lecture", "Deja de leer"),
        )
        commands.forEach { (command, phrases) ->
            phrases.forEach { phrase -> assertEquals(phrase, command, parseSosCommand(phrase)) }
        }
        for (phrase in listOf(
            "What should I do during a flood?",
            "Que dois-je faire en cas d’inondation ?",
            "¿Qué hacer durante una inundación?",
        )) {
            assertEquals(phrase, SosCommand.Guidance, parseSosCommand(phrase))
            assertEquals(phrase, GuideTopic.Flood, matchGuide(phrase).topic)
        }
    }

    @Test
    fun keepsASinglePersonAndVerbatimUrgentNeedsInAllThreeLanguages() {
        val descriptions = listOf(
            "There is one person. One person needs oxygen." to "One person needs oxygen",
            "Il y a une personne. Une personne a besoin d’oxygène." to "Une personne a besoin d’oxygène",
            "Hay una persona. Una persona necesita oxígeno." to "Una persona necesita oxígeno",
        )
        descriptions.forEach { (phrase, need) ->
            assertEquals(phrase, SpokenEmergency(null, 1, need), interpretEmergency(phrase))
        }
        assertEquals("", interpretEmergency("Personne n’a besoin d’oxygène.").urgentNeeds)
    }

    @Test
    fun negatedAndReportedInstructionsDoNotProposeSensitiveActions() {
        for (phrase in listOf(
            "Do not call emergency services.",
            "Don't share my location.",
            "Ne partage pas ma position.",
            "No llames a emergencias.",
            "My neighbor said call emergency services.",
            "Call emergency services and send my location.",
        )) {
            assertEquals(phrase, SosCommand.Describe, parseSosCommand(phrase))
        }
    }

    @Test
    fun leavesAmbiguousCountsAndNegatedIncidentsUnfilled() {
        assertEquals(SpokenEmergency(null, null, ""), interpretEmergency("There is no flooding. Nobody is bleeding."))
        assertEquals(SpokenEmergency(null, null, ""), interpretEmergency("We are three people, but we are four people."))
        assertNull(interpretEmergency("We are OK with my grandmother.").people)
        assertEquals("", interpretEmergency("I have diabetes. We are three people.").urgentNeeds)
    }

    @Test
    fun locationSelectionPrefersFreshAccurateDeviceFixesAndRejectsOldOrInvalidFixes() {
        val now = 200_000_000_000L
        val accurate = SosLocationFix(48.5, 2.2, 1730000000000L, now - 15_000_000_000L, 12f)
        val inaccurate = accurate.copy(elapsedRealtimeNanos = now - 2_000_000_000L, accuracyMeters = 200f)
        val expired = accurate.copy(elapsedRealtimeNanos = now - 120_000_000_000L, accuracyMeters = 2f)
        val invalid = accurate.copy(latitude = Double.NaN, accuracyMeters = 7f)
        assertEquals(accurate, bestSosLocation(listOf(inaccurate, expired, invalid, accurate), now))
        assertFalse(expired.isFresh(now))
        assertFalse(accurate.copy(elapsedRealtimeNanos = now + 1).isFresh(now))
        assertNull(bestSosLocation(listOf(expired, invalid), now))
    }
}
