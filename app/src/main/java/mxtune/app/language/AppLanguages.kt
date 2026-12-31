package mxtune.app.language

import android.app.LocaleManager
import android.content.Context
import android.content.res.Configuration
import android.os.Build
import android.os.LocaleList
import android.view.ContextThemeWrapper
import android.view.View
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.core.app.LocaleManagerCompat
import androidx.lifecycle.compose.LifecycleResumeEffect
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import mxtune.app.R
import mxtune.app.theme.Effects
import org.xmlpull.v1.XmlPullParser

internal val LocalAppLanguages = staticCompositionLocalOf<AppLanguages> { error("Missing language provider") }

private fun Context.languageCatalog() = LanguageCatalog(
    resources.getXml(R.xml.locales_config).use { xml ->
        buildList {
            while (xml.next() != XmlPullParser.END_DOCUMENT) {
                if (xml.eventType == XmlPullParser.START_TAG && xml.name == "locale") {
                    add(Locale.forLanguageTag(xml.getAttributeValue("http://schemas.android.com/apk/res/android", "name")))
                }
            }
        }
    },
    nativeNames = mapOf(
        "az" to getString(R.string.language_native_az),
        "id" to getString(R.string.language_native_id),
        "zh-CN" to getString(R.string.language_native_zh_cn),
        "zh-TW" to getString(R.string.language_native_zh_tw),
    ),
)

internal class AppLanguages(private val app: Context) {
    val catalog = app.languageCatalog()
    private val rows = ConcurrentHashMap<Locale, List<LanguageOption>>()
    private val preferences = app.getSharedPreferences("app_language", Context.MODE_PRIVATE)
    var selected by mutableStateOf<Locale?>(null)
        private set
    var system by mutableStateOf(Locale.ENGLISH)
        private set
    private var applied by mutableStateOf<Locale?>(null)
    val current get() = applied ?: system

    init {
        val saved = preferences.getString("locale", null)?.let(Locale::forLanguageTag)?.let(catalog::match)
        if (Build.VERSION.SDK_INT >= 33 && saved != null) {
            val manager = app.getSystemService(LocaleManager::class.java)
            if (manager.applicationLocales.isEmpty) manager.applicationLocales = LocaleList(saved)
            preferences.edit().remove("locale").apply()
        }
        refresh()
    }

    fun refresh() {
        val locales = LocaleManagerCompat.getSystemLocales(app)
        system = catalog.systemLanguage(List(locales.size()) { requireNotNull(locales[it]) })
        applied = if (Build.VERSION.SDK_INT >= 33) {
            val applicationLocales = app.getSystemService(LocaleManager::class.java).applicationLocales
            (0 until applicationLocales.size()).firstNotNullOfOrNull { catalog.match(applicationLocales[it]) }
        } else {
            preferences.getString("locale", null)?.let(Locale::forLanguageTag)?.let(catalog::match)
        }
        selected = applied
    }

    fun select(locale: Locale?) {
        selected = locale
    }

    fun options(displayLocale: Locale) = rows.computeIfAbsent(displayLocale) { target ->
        val context = app.createConfigurationContext(Configuration().apply { setLocale(target) })
        catalog.options(
            target,
            mapOf(
                "zh-CN" to context.getString(R.string.language_zh_cn),
                "zh-TW" to context.getString(R.string.language_zh_tw),
            ),
        )
    }

    fun applySelection() {
        val locale = selected
        if (locale == applied) return
        if (Build.VERSION.SDK_INT >= 33) {
            app.getSystemService(LocaleManager::class.java).applicationLocales =
                if (locale == null) LocaleList.getEmptyLocaleList() else LocaleList(locale)
        } else {
            preferences.edit().putString("locale", locale?.toLanguageTag()).apply()
        }
        applied = locale
    }
}

@Composable
private fun SyncLanguage(languages: AppLanguages) {
    LifecycleResumeEffect(LocalConfiguration.current.locales) {
        languages.refresh()
        onPauseOrDispose { languages.applySelection() }
    }
    val target = languages.selected ?: languages.system
    LaunchedEffect(languages.selected, target) {
        if (target != languages.current) launch(Dispatchers.Default) { languages.options(target) }
        val scale = coroutineContext[MotionDurationScale]?.scaleFactor ?: 1f
        delay((Effects.motion.duration(135) * scale).toLong())
        languages.applySelection()
    }
}

internal fun ComponentActivity.setLocalizedContent(content: @Composable () -> Unit) {
    val languages = AppLanguages(applicationContext)
    setContent {
        val configuration = LocalConfiguration.current
        SyncLanguage(languages)
        val displayLocale = languages.current
        val localized = remember(displayLocale) {
            ContextThemeWrapper(this, 0).apply {
                applyOverrideConfiguration(Configuration().apply { setLocale(displayLocale) })
            }
        }
        val localizedConfiguration = remember(configuration, displayLocale) {
            Configuration(configuration).apply { setLocale(displayLocale) }
        }
        val direction = if (localizedConfiguration.layoutDirection == View.LAYOUT_DIRECTION_RTL) {
            LayoutDirection.Rtl
        } else {
            LayoutDirection.Ltr
        }
        CompositionLocalProvider(
            LocalAppLanguages provides languages,
            LocalContext provides localized,
            LocalConfiguration provides localizedConfiguration,
            LocalLayoutDirection provides direction,
            content = content,
        )
    }
}
