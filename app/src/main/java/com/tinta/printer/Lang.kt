package com.tinta.printer

import android.content.Context
import android.content.res.Configuration
import java.util.Locale

/** Keeps the chosen app language (de, en, ar) and builds a localized context. */
object Lang {

    const val GERMAN = "de"
    const val ENGLISH = "en"
    const val ARABIC = "ar"

    val supported = listOf(GERMAN, ENGLISH, ARABIC)

    fun current(context: Context): String {
        val stored = context.getSharedPreferences(Store.FILE, Context.MODE_PRIVATE)
            .getString(Store.KEY_LANG, GERMAN)
        return if (stored != null && stored in supported) stored else GERMAN
    }

    fun set(context: Context, code: String) {
        if (code !in supported) return
        context.getSharedPreferences(Store.FILE, Context.MODE_PRIVATE)
            .edit()
            .putString(Store.KEY_LANG, code)
            .apply()
    }

    fun wrap(base: Context): Context {
        val locale = Locale.forLanguageTag(current(base))
        Locale.setDefault(locale)
        val configuration = Configuration(base.resources.configuration)
        configuration.setLocale(locale)
        configuration.setLayoutDirection(locale)
        return base.createConfigurationContext(configuration)
    }
}
