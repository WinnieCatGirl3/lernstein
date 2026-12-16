package com.example.util

import android.content.Context
import android.content.res.Configuration
import androidx.annotation.StringRes
import java.util.Locale

object LocaleHelper {
    private val supportedLanguages = setOf("de", "en", "fr", "es")

    fun normalizeLanguage(lang: String?): String {
        val normalized = lang?.trim()?.lowercase()?.take(2).orEmpty()
        return if (normalized in supportedLanguages) normalized else "de"
    }

    fun localeForLanguage(lang: String?): Locale {
        return when (normalizeLanguage(lang)) {
            "en" -> Locale.ENGLISH
            "fr" -> Locale.FRENCH
            "es" -> Locale("es", "ES")
            else -> Locale.GERMAN
        }
    }

    fun localizedConfiguration(baseConfig: Configuration, lang: String?): Configuration {
        val locale = localeForLanguage(lang)
        Locale.setDefault(locale)
        return Configuration(baseConfig).apply {
            setLocale(locale)
        }
    }

    fun Context.forAppLanguage(lang: String?): Context {
        val config = localizedConfiguration(resources.configuration, lang)
        return createConfigurationContext(config)
    }

    fun getString(
        context: Context,
        lang: String?,
        @StringRes resId: Int,
        vararg formatArgs: Any
    ): String {
        val localizedContext = context.forAppLanguage(lang)
        return if (formatArgs.isEmpty()) {
            localizedContext.getString(resId)
        } else {
            localizedContext.getString(resId, *formatArgs)
        }
    }

    val supportedTargetLanguages = listOf("en", "es", "fr", "it", "pt", "de", "ja")

    fun normalizeTargetLanguage(lang: String?): String {
        val normalized = lang?.trim()?.lowercase()?.take(2).orEmpty()
        return if (normalized in supportedTargetLanguages) normalized else ""
    }

    fun ttsLocaleFor(lang: String?): Locale {
        return when (lang?.trim()?.lowercase()?.take(2)) {
            "en" -> Locale.US
            "fr" -> Locale.FRENCH
            "es" -> Locale("es", "ES")
            "it" -> Locale.ITALIAN
            "pt" -> Locale("pt", "PT")
            "ja" -> Locale.JAPANESE
            "de" -> Locale.GERMAN
            else -> Locale.GERMAN
        }
    }

    fun isGenericGeneralSubject(subject: String): Boolean {
        val normalized = subject.trim().lowercase()
        return normalized.isBlank() ||
            normalized == "allgemein" ||
            normalized == "general" ||
            normalized == "général"
    }

    fun displaySubject(subject: String, localizedGeneral: String): String {
        return if (isGenericGeneralSubject(subject)) localizedGeneral else subject.trim()
    }
}
