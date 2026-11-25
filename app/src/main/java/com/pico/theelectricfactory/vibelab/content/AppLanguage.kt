package com.pico.theelectricfactory.vibelab.content

import android.content.Context
import android.content.res.Configuration
import android.content.res.Resources
import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateOf
import java.util.Locale

/**
 * The languages the interface is written in. English is the default; [label] is each language's
 * own name for itself, so it reads the same whichever language is showing.
 */
internal enum class AppLanguage(val tag: String, val label: String) {
    English("en", "English"),
    Chinese("zh", "中文");

    val locale: Locale = Locale.forLanguageTag(tag)
}

/**
 * Which language the interface is in, and the strings in it.
 *
 * **One app-wide state, not a `CompositionLocal`.** The panels are not one composition: the boards,
 * the options and the trash each live on an entity of their own and are composed separately, so a
 * local provided at the root does not reach all of them. A snapshot state read by [appString] does —
 * every composition that reads it recomposes when it changes, which is what makes a switch take
 * effect at once, without restarting the activity.
 *
 * **Not the system's per-app locale either.** Changing that recreates the activity, and with it the
 * container and the scene.
 *
 * On first run the language follows the device — Chinese if its language is Chinese, English
 * otherwise — and that choice is saved at once; from then on only [select] changes it.
 * Only the interface's strings follow it: images, 3D assets, audio and what the user wrote are left
 * as they are.
 */
internal object LanguageSettings {
    private val language = mutableStateOf(AppLanguage.English)
    private val localized = HashMap<AppLanguage, Resources>()
    private lateinit var appContext: Context

    /** The language the interface is in. Read it in a composable and that composable follows it. */
    val current: State<AppLanguage> get() = language

    /** Reads the saved choice, or makes the first-run one. Call once, before any UI is composed. */
    fun init(context: Context) {
        appContext = context.applicationContext
        val prefs = appContext.getSharedPreferences(SETTINGS_PREFS, Context.MODE_PRIVATE)
        val saved = prefs.getString(KEY_LANGUAGE, null)?.let { tag -> AppLanguage.entries.find { it.tag == tag } }
        language.value =
            saved
                ?: deviceLanguage(appContext).also {
                    prefs.edit().putString(KEY_LANGUAGE, it.tag).apply()
                }
    }

    /** Switches the interface to [choice] — every panel follows at once — and remembers it. */
    fun select(choice: AppLanguage) {
        if (choice == language.value) return
        language.value = choice
        appContext.getSharedPreferences(SETTINGS_PREFS, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_LANGUAGE, choice.tag)
            .apply()
    }

    /** The app's resources in [choice], whatever the device's own locale is. Cached per language. */
    fun resources(choice: AppLanguage = language.value): Resources =
        localized.getOrPut(choice) {
            val config = Configuration(appContext.resources.configuration).apply { setLocale(choice.locale) }
            appContext.createConfigurationContext(config).resources
        }

    private fun deviceLanguage(context: Context): AppLanguage {
        val device = context.resources.configuration.locales[0]
        return if (device.language == AppLanguage.Chinese.tag) AppLanguage.Chinese else AppLanguage.English
    }

    private const val KEY_LANGUAGE = "language"
}

/** The app's settings file — the language and whether the introduction was closed. */
internal const val SETTINGS_PREFS = "settings"

/**
 * The string [id] in the interface's current language. Use it instead of `stringResource`, which
 * follows the device's locale rather than the user's choice.
 */
@Composable
internal fun appString(@StringRes id: Int): String =
    LanguageSettings.resources(LanguageSettings.current.value).getString(id)
