package mxtune.app.language

import java.io.File
import java.util.Locale
import javax.xml.parsers.DocumentBuilderFactory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.w3c.dom.Element

class LanguageCatalogTest {
    private val res = File("src/main/res")
    private fun attributes(file: File, element: String, attribute: String): List<String> {
        val nodes = DocumentBuilderFactory.newInstance().newDocumentBuilder()
            .parse(file).getElementsByTagName(element)
        return List(nodes.length) { (nodes.item(it) as Element).getAttribute(attribute) }
    }

    private val tags = attributes(res.resolve("xml/locales_config.xml"), "locale", "android:name")
    private val catalog = LanguageCatalog(tags.map(Locale::forLanguageTag))

    @Test
    fun pickerAndSystemExposeExactlyTheTranslatedLocales() {
        val translations = res.listFiles().orEmpty().filter { it.resolve("strings.xml").exists() }
        val actual = translations.map { folder ->
            when (folder.name) {
                "values" -> "ru"
                "values-in" -> "id"
                else -> folder.name.removePrefix("values-").replace(Regex("-r(?=[A-Z])"), "-")
            }
        }
        assertEquals(actual.sorted(), tags.sorted())
        assertEquals(36, tags.distinct().size)
        translations.forEach { folder ->
            val keys = attributes(folder.resolve("strings_language.xml"), "string", "name")
            val required = listOf("settings_language", "language_system", "language_search_hint", "language_zh_cn", "language_zh_tw")
            assertTrue(folder.name, keys.containsAll(required))
        }
    }

    @Test
    fun systemUsesFirstSupportedPreferenceOrEnglish() {
        fun pick(vararg prefs: String) = catalog.systemLanguage(prefs.map(Locale::forLanguageTag)).toLanguageTag()
        assertEquals("ru", pick("da", "ru-RU", "en-GB"))
        assertEquals("de", pick("de-AT", "ru"))
        assertEquals("id", pick("in-ID"))
        assertEquals("en", pick("da", "is"))
        assertEquals("en", pick())
        assertNull(catalog.match(Locale.forLanguageTag("und")))
    }

    @Test
    fun regionalVariantsMatchScriptAndCountry() {
        fun match(tag: String) = catalog.match(Locale.forLanguageTag(tag))?.toLanguageTag()
        for (tag in tags) assertEquals(tag, match(tag))
        assertEquals("zh-TW", match("zh-Hant"))
        assertEquals("zh-TW", match("zh-HK"))
        assertEquals("zh-CN", match("zh-Hans-HK"))
        assertEquals("zh-CN", match("zh-SG"))
        assertEquals("pt-BR", match("pt"))
        assertEquals("pt-PT", match("pt-AO"))
    }

    @Test
    fun searchAcceptsNativeAndTranslatedNamesAcrossScripts() {
        val options = catalog.options(Locale.forLanguageTag("ru"))
        fun find(query: String) = options.filter { it.matches(languageSearchKey(query).split(' ')) }.map { it.key }
        assertEquals(listOf("de"), find("  DEUTsch   "))
        assertEquals(listOf("de"), find("немЕц"))
        assertEquals(listOf("pt-BR"), find("Brasil PORTUGUES"))
        assertEquals(setOf("pt-PT", "pt-BR"), find("португаль").toSet())
        assertEquals(listOf("vi"), find("tieng viet"))
        assertEquals(listOf("ar"), find("العَرَبِيَّة"))
        assertEquals(listOf("tr"), find("TURKCE"))
        assertEquals(listOf("pl"), find("POLSKI"))
        assertTrue(find("xyzzy").isEmpty())
    }

    @Test
    fun localizedScriptNamesKeepRegionSearchable() {
        val names = mapOf("zh-CN" to "简体中文（中国）", "zh-TW" to "繁體中文（台灣）")
        val labels = mapOf("zh-CN" to "Chinese (Simplified)", "zh-TW" to "Chinese (Traditional)")
        val options = LanguageCatalog(catalog.languages, names).options(Locale.ENGLISH, labels)
        val taiwan = options.single { it.matches(listOf("taiwan")) }
        assertEquals("zh-TW", taiwan.key)
        assertEquals(names["zh-TW"], taiwan.title)
        assertTrue(taiwan.matches(listOf("traditional")))
        assertEquals("zh-CN", options.single { it.matches(listOf("simplified")) }.key)
    }

    @Test
    fun labelsStayDistinctAndOrderingSurvivesLocaleChanges() {
        val expected = catalog.sorted
        for (locale in catalog.languages) {
            val rows = catalog.options(locale)
            assertEquals(expected, rows.map { it.locale })
            assertNull(rows.single { it.locale == locale }.subtitle)
            assertFalse(rows.any { it.title.isBlank() || it.title == it.subtitle })
            for (prefix in listOf("zh-", "pt-")) {
                assertEquals(2, rows.filter { it.key.startsWith(prefix) }.map { it.title }.distinct().size)
            }
        }
    }
}
