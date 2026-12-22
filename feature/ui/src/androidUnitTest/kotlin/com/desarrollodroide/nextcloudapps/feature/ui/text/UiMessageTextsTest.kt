package com.desarrollodroide.nextcloudapps.feature.ui.text

import com.desarrollodroide.nextcloudapps.model.text.UiMessage
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.w3c.dom.Element

/**
 * Every [UiMessage] has its text in both platforms, and it is the same one. On Android the compiler already asks for
 * it; on iOS a missing one would show the name of the message.
 */
class UiMessageTextsTest {

    /** The text, or "one | other" for the ones that count something, with the gaps written as `{1}`. */
    private fun android(): Map<String, String> {
        val xml = DocumentBuilderFactory.newInstance().newDocumentBuilder()
            .parse(File("src/androidMain/res/values/messages.xml"))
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

    private fun ios(): Map<String, String> {
        val catalog = Json.parseToJsonElement(File("../../iosApp/iosApp/Messages.xcstrings").readText()).jsonObject
        return catalog.getValue("strings").jsonObject.mapValues { (_, entry) ->
            val english = entry.jsonObject.getValue("localizations").jsonObject.getValue("en").jsonObject
            val plural = english["variations"]?.jsonObject?.getValue("plural")?.jsonObject
            if (plural == null) english.value() else plural.values.joinToString(" | ") { it.jsonObject.value() }
        }
    }

    private fun JsonObject.value() = getValue("stringUnit").jsonObject.getValue("value").jsonPrimitive.content.gaps()

    private fun String.gaps() = replace(Regex("%(\\d)\\$(?:s|d|@|lld)"), "{$1}")

    @Test
    fun `every message has the same text on Android and on iOS`() {
        val names = UiMessage.entries.map { it.name }.toSet()
        assertEquals(names, android().keys, "messages.xml")
        assertEquals(names, ios().keys, "Messages.xcstrings")
        android().forEach { (name, text) -> assertEquals(text, ios()[name], name) }
    }
}
