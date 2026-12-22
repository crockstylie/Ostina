package fr.antoinehory.ostinati.ui.util

import android.app.LocaleManager
import android.content.Context
import android.content.res.Configuration
import android.os.Build
import android.os.LocaleList
import java.util.Locale

/**
 * Application dynamique de la langue in-app (API 29–37, sans dépendance AppCompat).
 * Un tag vide `""` suit la langue du système.
 */
object LocaleHelper {

    val SUPPORTED_LANGUAGE_TAGS = listOf("", "fr", "en", "de", "es", "pt")

    fun wrapContext(base: Context, languageTag: String): Context {
        val normalized = languageTag.trim().lowercase(Locale.ROOT)
        if (normalized.isEmpty()) return base
        val locale = Locale.forLanguageTag(normalized)
        Locale.setDefault(locale)
        val config = Configuration(base.resources.configuration)
        config.setLocales(LocaleList(locale))
        return base.createConfigurationContext(config)
    }

    fun applyRuntimeLocale(context: Context, languageTag: String) {
        val normalized = languageTag.trim().lowercase(Locale.ROOT)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val manager = context.getSystemService(LocaleManager::class.java)
            manager?.applicationLocales = if (normalized.isEmpty()) {
                LocaleList.getEmptyLocaleList()
            } else {
                LocaleList.forLanguageTags(normalized)
            }
        }
    }
}
