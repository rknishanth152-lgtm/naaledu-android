package com.naaledu.app.core.i18n

import android.content.Context
import android.content.ContextWrapper
import android.content.res.Configuration
import android.content.res.Resources
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ProvidedValue
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.core.os.LocaleListCompat
import java.util.Locale

/** Supported per-device languages. Switching never touches other family phones. */
enum class AppLanguage(val tag: String) {
    ENGLISH("en"),
    TAMIL("ta"),
    ;

    companion object {
        val DEFAULT = ENGLISH
        fun fromTag(tag: String?): AppLanguage = entries.firstOrNull { it.tag == tag } ?: DEFAULT
    }
}

/**
 * Instant in-place language switch WITHOUT `activity.recreate()`.
 *
 * Overrides LocalConfiguration + LocalContext (via createConfigurationContext) + LocalResources
 * for everything below it. The Nav3 back stack must be hoisted ABOVE this provider so it survives
 * a switch. LocalOnBackPressedDispatcherOwner / LocalActivityResultRegistryOwner are captured from
 * the Activity scope and re-provided, and the wrapper context still chains to the Activity, so
 * back handling, Photo Picker launchers and `findActivity()` keep working.
 */
@Composable
fun NaaleduLocaleProvider(
    language: AppLanguage,
    content: @Composable () -> Unit,
) {
    val baseContext = LocalContext.current
    val baseConfiguration = LocalConfiguration.current
    val backOwner = LocalOnBackPressedDispatcherOwner.current
    val resultOwner = LocalActivityResultRegistryOwner.current

    val locale = remember(language) { Locale.forLanguageTag(language.tag) }
    val localizedConfiguration = remember(baseConfiguration, locale) {
        Configuration(baseConfiguration).apply {
            setLocale(locale)
            setLayoutDirection(locale)
        }
    }
    val localizedContext = remember(baseContext, localizedConfiguration) {
        LocalizedContext(
            base = baseContext,
            localizedResources = baseContext.createConfigurationContext(localizedConfiguration).resources,
        )
    }

    val provided = buildList<ProvidedValue<*>> {
        add(LocalConfiguration provides localizedConfiguration)
        add(LocalContext provides localizedContext)
        add(LocalResources provides localizedContext.resources)
        if (backOwner != null) add(LocalOnBackPressedDispatcherOwner provides backOwner)
        if (resultOwner != null) add(LocalActivityResultRegistryOwner provides resultOwner)
    }
    CompositionLocalProvider(*provided.toTypedArray(), content = content)
}

/** Keeps the Activity in the ContextWrapper chain while serving localized resources. */
private class LocalizedContext(
    base: Context,
    private val localizedResources: Resources,
) : ContextWrapper(base) {
    override fun getResources(): Resources = localizedResources
}

/**
 * Persists the choice for the system per-app language setting (API 33+ LocaleManager; AppCompat
 * auto-store below). MainActivity declares configChanges="locale|layoutDirection", so this never
 * recreates the Activity — the Compose override above does the visible switch.
 */
fun applyApplicationLocale(language: AppLanguage) {
    AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags(language.tag))
}
