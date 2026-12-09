package com.visor.archivos.ui

import android.app.Activity
import android.app.LocaleManager
import android.content.Context
import android.content.res.Configuration
import android.os.Build
import android.os.LocaleList
import java.util.Locale

/**
 * Idioma de la app: el del móvil (si es español, en español; si no, en inglés) o uno elegido a mano.
 *
 * En Android 13 o posterior se usa el idioma por app del sistema (también aparece en Ajustes → Apps →
 * Visor → Idioma). En versiones anteriores se guarda aquí y cada pantalla lo aplica al crearse.
 */
object Lang {
    enum class Choice(val tag: String?) { AUTO(null), ES("es"), EN("en") }

    private const val PREFS = "idioma"
    private const val KEY = "elegido"

    fun choice(context: Context): Choice {
        if (Build.VERSION.SDK_INT >= 33) {
            val locales = context.getSystemService(LocaleManager::class.java)?.applicationLocales
            val language = locales?.takeIf { !it.isEmpty }?.get(0)?.language
            return Choice.entries.firstOrNull { it.tag == language } ?: Choice.AUTO
        }
        val saved = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY, null)
        return Choice.entries.firstOrNull { it.name == saved } ?: Choice.AUTO
    }

    /** Cambia el idioma y vuelve a crear la pantalla para que se vea al momento. */
    fun choose(activity: Activity, choice: Choice) {
        if (Build.VERSION.SDK_INT >= 33) {
            // El sistema recrea las pantallas por su cuenta
            activity.getSystemService(LocaleManager::class.java)?.applicationLocales =
                choice.tag?.let { LocaleList.forLanguageTags(it) } ?: LocaleList.getEmptyLocaleList()
        } else {
            activity.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY, choice.name).commit()
            activity.recreate()
        }
    }

    /** Idioma que se ve ahora: el elegido o, en automático, el del móvil (español o, si no, inglés). */
    fun effective(context: Context): Choice = when (val c = choice(context)) {
        Choice.AUTO -> if (systemLanguage(context) == "es") Choice.ES else Choice.EN
        else -> c
    }

    /** Para envolver el contexto de cada pantalla o servicio (attachBaseContext) en Android 12 o anterior. */
    fun wrap(base: Context): Context {
        if (Build.VERSION.SDK_INT >= 33) return base
        val tag = choice(base).tag ?: return base
        val locale = Locale.forLanguageTag(tag)
        Locale.setDefault(locale)
        val config = Configuration(base.resources.configuration).apply { setLocale(locale) }
        return base.createConfigurationContext(config)
    }

    /** Contexto con los textos en el idioma de la app, para el código que no tiene una pantalla a mano. */
    fun strings(context: Context): Context = wrap(context)

    private fun systemLanguage(context: Context): String {
        val system = if (Build.VERSION.SDK_INT >= 33) {
            context.getSystemService(LocaleManager::class.java)?.systemLocales
        } else {
            android.content.res.Resources.getSystem().configuration.locales
        }
        return system?.takeIf { !it.isEmpty }?.get(0)?.language ?: Locale.getDefault().language
    }
}
