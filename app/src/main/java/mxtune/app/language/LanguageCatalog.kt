package mxtune.app.language

import java.text.Collator
import java.text.Normalizer
import java.util.Locale

internal class LanguageCatalog(
    val languages: List<Locale>,
    private val nativeNames: Map<String, String> = emptyMap(),
) {
    private val byLanguage = languages.groupBy { it.language }

    fun nativeName(locale: Locale) = nativeNames[locale.toLanguageTag()] ?: locale.languageName(locale)

    val sorted by lazy {
        val collator = Collator.getInstance(Locale.ROOT)
        languages.sortedWith(compareBy(collator) { nativeName(it) })
    }

    fun match(locale: Locale): Locale? {
        val variants = byLanguage[locale.language] ?: return null
        val region = when (locale.language) {
            "zh" -> when {
                locale.script == "Hant" -> "TW"
                locale.script == "Hans" -> "CN"
                locale.country in setOf("TW", "HK", "MO") -> "TW"
                else -> "CN"
            }
            "pt" -> if (locale.country in setOf("", "BR")) "BR" else "PT"
            else -> locale.country
        }
        return variants.firstOrNull { it.country == region } ?: variants.first()
    }

    fun systemLanguage(preferences: List<Locale>): Locale =
        preferences.firstNotNullOfOrNull(::match) ?: Locale.ENGLISH
}

private fun Locale.languageName(displayLocale: Locale): String =
    getDisplayName(displayLocale).replaceFirstChar { char ->
        if (char.isLowerCase()) char.titlecase(displayLocale) else char.toString()
    }

private val marks = Regex("\\p{M}+")
private val separators = Regex("[^\\p{L}\\p{N}]+")

internal fun languageSearchKey(value: String): String =
    Normalizer.normalize(value.lowercase(Locale.ROOT), Normalizer.Form.NFKD)
        .replace(marks, "")
        .replace("ß", "ss")
        .replace('ı', 'i')
        .replace('ł', 'l')
        .replace('đ', 'd')
        .replace('ς', 'σ')
        .replace('ي', 'ی')
        .replace('ك', 'ک')
        .replace(separators, " ")
        .trim()

internal data class LanguageOption(
    val locale: Locale?,
    val title: String,
    val subtitle: String?,
    private val region: String = "",
) {
    val key = locale?.toLanguageTag().orEmpty()
    private val index by lazy { languageSearchKey(listOfNotNull(title, subtitle, region).joinToString(" ")) }

    fun matches(terms: List<String>) = terms.all { it in index }
}

internal fun LanguageCatalog.options(
    displayLocale: Locale,
    translations: Map<String, String> = emptyMap(),
): List<LanguageOption> =
    sorted.map { locale ->
        val native = nativeName(locale)
        val translated = translations[locale.toLanguageTag()] ?: locale.languageName(displayLocale)
        val subtitle = translated.takeUnless { locale == displayLocale || it.equals(native, ignoreCase = true) }
        val region = if (locale.language == "zh") locale.getDisplayCountry(displayLocale) else ""
        LanguageOption(locale, native, subtitle, region)
    }
