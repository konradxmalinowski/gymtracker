package com.konradmalinowski.gymtracker.data.settings

import android.app.LocaleManager
import android.content.Context
import android.content.res.Resources
import android.os.Build
import android.os.LocaleList
import androidx.core.content.edit
import com.konradmalinowski.gymtracker.domain.AppLanguage
import com.konradmalinowski.gymtracker.domain.tr
import java.util.Locale

enum class LanguageChoice(val tag: String?) {
    PHONE(null),
    ENGLISH("en"),
    POLISH("pl");

    /** Languages carry their own names, so the right one can be found from the wrong one. */
    val label get() = when (this) {
        PHONE -> tr("As phone", "Jak telefon")
        ENGLISH -> "English"
        POLISH -> "Polski"
    }

    companion object {
        private const val KEY = "tag"
        // Read before the first frame, which DataStore cannot promise.
        private fun Context.choiceStore() = getSharedPreferences("language", Context.MODE_PRIVATE)

        fun current(context: Context): LanguageChoice {
            val tag = if (Build.VERSION.SDK_INT >= 33) {
                context.getSystemService(LocaleManager::class.java).applicationLocales.takeIf { !it.isEmpty }?.get(0)?.language
            } else {
                context.choiceStore().getString(KEY, null)
            }
            return entries.firstOrNull { it.tag == tag } ?: PHONE
        }

        /** From Android 13 the system keeps the choice and restarts the activity; on older versions the caller has to. */
        fun set(context: Context, choice: LanguageChoice): Boolean {
            if (Build.VERSION.SDK_INT >= 33) {
                context.getSystemService(LocaleManager::class.java).applicationLocales = choice.tag?.let(LocaleList::forLanguageTags) ?: LocaleList.getEmptyLocaleList()
                return false
            }
            context.choiceStore().edit(commit = true) { putString(KEY, choice.tag) }
            return true
        }

        /** Returns true when the texts on screen are now in the wrong language. */
        fun apply(context: Context): Boolean {
            val language = current(context).tag ?: phoneLanguage(context)
            val polish = language == "pl"
            return (polish != AppLanguage.polish).also { AppLanguage.polish = polish }
        }

        private fun phoneLanguage(context: Context) =
            if (Build.VERSION.SDK_INT >= 33) context.getSystemService(LocaleManager::class.java).systemLocales[0].language
            else Resources.getSystem().configuration.locales[0].language

        /** Date pickers and other library texts read the locale from the context. */
        fun wrap(base: Context): Context {
            if (Build.VERSION.SDK_INT >= 33) return base
            val tag = current(base).tag ?: return base
            val config = android.content.res.Configuration(base.resources.configuration).apply { setLocale(Locale.forLanguageTag(tag)) }
            return base.createConfigurationContext(config)
        }
    }
}
