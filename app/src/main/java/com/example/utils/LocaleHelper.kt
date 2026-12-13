package com.example.utils

import android.content.Context
import android.content.ContextWrapper
import android.content.res.Configuration
import android.content.res.Resources
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import java.util.Locale

object AppLanguages {
    const val ENGLISH = "English"
    const val HINDI = "Hindi"

    val supported: List<Pair<String, String>> = listOf(
        ENGLISH to "English",
        HINDI to "हिन्दी (Hindi)"
    )

    fun toLocale(language: String): Locale {
        return when (language.trim().lowercase()) {
            "hindi", "hi", "हिन्दी" -> Locale.forLanguageTag("hi-IN")
            else -> Locale.ENGLISH
        }
    }

    fun displayLabel(language: String): String {
        return when (language.trim().lowercase()) {
            "hindi", "hi", "हिन्दी" -> "हिन्दी"
            else -> ENGLISH
        }
    }
}

private class LocaleContextWrapper(
    base: Context,
    private val localizedResources: Resources
) : ContextWrapper(base) {
    override fun getResources(): Resources = localizedResources
}

@Composable
fun ProvideAppLocale(
    preferredLanguage: String,
    content: @Composable () -> Unit
) {
    val baseContext = LocalContext.current
    val currentConfig = LocalConfiguration.current
    val locale = remember(preferredLanguage) { AppLanguages.toLocale(preferredLanguage) }

    val (localizedConfig, localizedContext) = remember(baseContext, currentConfig, locale) {
        val updatedConfig = Configuration(currentConfig).apply {
            setLocale(locale)
        }
        val configContext = baseContext.createConfigurationContext(updatedConfig)
        val wrapped = LocaleContextWrapper(baseContext, configContext.resources)
        updatedConfig to wrapped
    }

    CompositionLocalProvider(
        LocalConfiguration provides localizedConfig,
        LocalContext provides localizedContext,
        content = content
    )
}
