package com.cairn.emergency.ui.voice

import java.util.Locale

internal fun speechLanguageTag(appTag: String, deviceTags: List<String>): String {
    val selected = speechLocale(appTag) ?: Locale.US
    if (selected.country.isNotEmpty()) return selected.toLanguageTag()

    val deviceLocale = deviceTags.asSequence().mapNotNull(::speechLocale)
        .firstOrNull { it.language == selected.language && it.country.isNotEmpty() }
    return deviceLocale?.toLanguageTag() ?: when (selected.language) {
        "fr" -> "fr-FR"
        "es" -> "es-ES"
        "en" -> "en-US"
        else -> selected.toLanguageTag()
    }
}

internal fun supportedSpeechTag(requested: String, advertised: List<String>): String? {
    val target = speechLocale(requested) ?: return null
    val compatible = advertised.mapNotNull(::speechLocale).filter { it.language == target.language }
    return when {
        target in compatible -> target.toLanguageTag()
        else -> compatible.firstOrNull { it.country.isNotEmpty() }?.toLanguageTag()
            ?: target.toLanguageTag().takeIf { compatible.isNotEmpty() }
    }
}

internal fun reportsDifferentSpeechLanguage(requested: String, detected: String?): Boolean {
    val detectedLanguage = detected?.let(::speechLocale)?.language ?: return false
    return speechLocale(requested)?.language?.let { it != detectedLanguage } == true
}

private fun speechLocale(tag: String): Locale? = Locale.forLanguageTag(tag.trim().replace('_', '-'))
    .takeIf { it.language.isNotEmpty() }
