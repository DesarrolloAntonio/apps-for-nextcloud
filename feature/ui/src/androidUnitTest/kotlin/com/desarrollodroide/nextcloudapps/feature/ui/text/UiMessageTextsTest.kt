package com.desarrollodroide.nextcloudapps.feature.ui.text

import com.desarrollodroide.nextcloudapps.model.text.UiMessage
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.w3c.dom.Element

/**
 * Every [UiMessage] has its text in both platforms, and it is the same one, in English and in each translation. On
 * Android the compiler already asks for it; on iOS a missing one would show the name of the message.
 */
class UiMessageTextsTest {

    /** The text, or "one | other" for the ones that count something, with the gaps written as `{1}`. */
    private fun android(folder: String = "values"): Map<String, String> {
        val xml = DocumentBuilderFactory.newInstance().newDocumentBuilder()
            .parse(File("src/androidMain/res/$folder/messages.xml"))
        fun texts(tag: String) = xml.getElementsByTagName(tag).let { nodes -> List(nodes.length) { nodes.item(it) as Element } }
        val plain = texts("string").associate { it.name() to it.textContent.unescape() }
        val counted = texts("plurals").associate { plural ->
            val forms = plural.getElementsByTagName("item").let { items -> List(items.length) { items.item(it) as Element } }
            plural.name() to forms.joinToString(" | ") { it.textContent.unescape() }
        }
        return plain + counted
    }

    private fun Element.name() = getAttribute("name").removePrefix("message_").uppercase()

    private fun String.unescape() = removeSurrounding("\"").replace("\\'", "'").replace("\\\"", "\"").gaps()

    private val catalogs = listOf(
        "iosApp/Localizable.xcstrings", "iosApp/Messages.xcstrings", "iosApp/InfoPlist.xcstrings",
        "ShareExtension/Localizable.xcstrings"
    )

    private fun catalog(path: String) =
        Json.parseToJsonElement(File("../../iosApp/$path").readText()).jsonObject.getValue("strings").jsonObject

    /** The ones of [language], which is empty if the catalog doesn't have it. */
    private fun ios(language: String = "en"): Map<String, String> =
        catalog("iosApp/Messages.xcstrings").mapNotNull { (name, entry) ->
            entry.texts(language)?.let { name to it.joinToString(" | ").gaps() }
        }.toMap()

    /** One text, or the two of a count. */
    private fun JsonElement.texts(language: String): List<String>? {
        val text = jsonObject["localizations"]?.jsonObject?.get(language)?.jsonObject ?: return null
        val plural = text["variations"]?.jsonObject?.getValue("plural")?.jsonObject
        return plural?.values?.map { it.jsonObject.value() } ?: listOf(text.value())
    }

    private fun JsonObject.value() = getValue("stringUnit").jsonObject.getValue("value").jsonPrimitive.content

    private fun String.gaps() = replace(Regex("%(\\d)\\$(?:s|d|@|lld)"), "{$1}")

    @Test
    fun `every message has the same text on Android and on iOS`() {
        val names = UiMessage.entries.map { it.name }.toSet()
        assertEquals(names, android().keys, "messages.xml")
        assertEquals(names, ios().keys, "Messages.xcstrings")
        val ios = ios()
        android().forEach { (name, text) -> assertEquals(text, ios[name], name) }
    }

    @Test
    fun `every translation of the messages is complete and is the same on Android and on iOS`() {
        val names = UiMessage.entries.map { it.name }.toSet()
        val folders = File("src/androidMain/res").list().orEmpty().filter { it.startsWith("values-") }
        assertTrue(folders.isNotEmpty(), "No translation found")
        folders.forEach { folder ->
            val android = android(folder)
            assertEquals(names, android.keys, "$folder/messages.xml")
            // A language can be on one platform only.
            val ios = ios(folder.removePrefix("values-")).ifEmpty { return@forEach }
            android.forEach { (name, text) -> assertEquals(text, ios[name], "$folder $name") }
        }
    }

    /** On Android, lint looks at this. */
    @Test
    fun `no text of iOS is missing in a language the catalog has`() {
        catalogs.forEach { path ->
            val texts = catalog(path).filterValues { it.jsonObject["shouldTranslate"]?.jsonPrimitive?.content != "false" }
            val languages = texts.values.flatMap { it.jsonObject["localizations"]?.jsonObject?.keys.orEmpty() }.toSet() - "en"
            languages.forEach { language ->
                assertEquals(emptySet(), texts.filterValues { it.texts(language) == null }.keys, "$path $language")
            }
        }
    }

    /** With a gap of more, or of another kind, iOS crashes when it writes the text. On Android, lint looks at this. */
    @Test
    fun `every translation on iOS has the same gaps as the English text`() {
        catalogs.forEach { path ->
            catalog(path).forEach { (key, entry) ->
                val expected = (entry.texts("en") ?: listOf(key)).last().kindsOfGaps()
                val languages = entry.jsonObject["localizations"]?.jsonObject?.keys.orEmpty()
                languages.forEach { language ->
                    val texts = entry.texts(language).orEmpty()
                    texts.forEach { assertEquals(expected, it.kindsOfGaps(), "$path $language: $key") }
                }
            }
        }
    }

    /** `%2$@ of %1$lld` is `1=lld, 2=@`; without a number, the order is the one in the text. */
    private fun String.kindsOfGaps(): Map<Int, String> = Regex("%(?:(\\d)\\$)?(@|lld|ld|d)").findAll(this)
        .mapIndexed { index, gap -> (gap.groupValues[1].toIntOrNull() ?: (index + 1)) to gap.groupValues[2] }
        .toMap()
}
