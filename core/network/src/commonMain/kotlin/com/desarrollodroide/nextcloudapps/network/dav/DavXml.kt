package com.desarrollodroide.nextcloudapps.network.dav

/** The server answered something that is not the XML that was asked for, or it was cut halfway. */
class DavFormatException(message: String) : IllegalArgumentException(message)

/** The name of an element: its namespace and not its prefix, which each server chooses. */
internal data class DavName(val namespace: String, val local: String)

internal object DavNames {
    const val DAV = "DAV:"
    const val CALDAV = "urn:ietf:params:xml:ns:caldav"
    const val APPLE = "http://apple.com/ns/ical/"
    const val OWNCLOUD = "http://owncloud.org/ns"
    const val NEXTCLOUD = "http://nextcloud.com/ns"

    val ETAG = DavName(DAV, "getetag")
    val CONTENT_TYPE = DavName(DAV, "getcontenttype")
    val DISPLAY_NAME = DavName(DAV, "displayname")
    val RESOURCE_TYPE = DavName(DAV, "resourcetype")
    val PRIVILEGES = DavName(DAV, "current-user-privilege-set")
    val PRINCIPAL = DavName(DAV, "current-user-principal")
    val OWNER = DavName(DAV, "owner")
    val SYNC_TOKEN = DavName(DAV, "sync-token")
    val HREF = DavName(DAV, "href")
    val COLLECTION = DavName(DAV, "collection")
    val CALENDAR_HOME = DavName(CALDAV, "calendar-home-set")
    val CALENDAR_DATA = DavName(CALDAV, "calendar-data")
    val COMPONENTS = DavName(CALDAV, "supported-calendar-component-set")
    val COLOR = DavName(APPLE, "calendar-color")
    val ORDER = DavName(APPLE, "calendar-order")
    val OWNER_NAME = DavName(NEXTCLOUD, "owner-displayname")
    val DELETED_CALENDAR = DavName(NEXTCLOUD, "deleted-calendar")

    /** What goes in the first element of a request to use these prefixes: `d`, `c`, `a`, `o` and `nc`. */
    const val DECLARED =
        "xmlns:d=\"$DAV\" xmlns:c=\"$CALDAV\" xmlns:a=\"$APPLE\" xmlns:o=\"$OWNCLOUD\" xmlns:nc=\"$NEXTCLOUD\""
}

internal fun String.escapedForXml(): String =
    replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;")

/** An element with what is inside. [text] is its own, without the one of its children. */
internal data class DavElement(
    val namespace: String,
    val name: String,
    val attributes: Map<String, String>,
    val children: List<DavElement>,
    val text: String
) {
    fun matches(name: DavName) = namespace == name.namespace && this.name == name.local

    fun child(name: DavName): DavElement? = children.firstOrNull { it.matches(name) }

    fun childrenNamed(name: DavName): List<DavElement> = children.filter { it.matches(name) }

    fun attribute(name: String): String? = attributes[name]
}

/**
 * Reads the XML a DAV server answers. By hand because it is little: elements, attributes, entities and `CDATA`; no
 * document types, which such an answer does not carry and are where the dangers of XML are.
 *
 * It goes forward once, without regular expressions: an answer with every task of a list may take megabytes.
 */
internal fun parseDavXml(xml: String): DavElement = DavXmlReader(xml).read()

private class DavXmlReader(private val xml: String) {

    private class Open(
        val tag: String,
        val namespace: String,
        val name: String,
        val attributes: Map<String, String>,
        val scope: Map<String, String>
    ) {
        val children = mutableListOf<DavElement>()
        val text = StringBuilder()
    }

    private var at = 0

    fun read(): DavElement {
        val open = ArrayDeque<Open>()
        while (at < xml.length) {
            val tag = xml.indexOf('<', at)
            if (tag < 0) break
            if (tag > at) open.lastOrNull()?.text?.append(unescape(xml.substring(at, tag)))
            at = tag
            when {
                xml.startsWith("<!--", at) -> skipPast("-->")
                xml.startsWith("<![CDATA[", at) -> {
                    val end = xml.indexOf("]]>", at).orFail("CDATA without its end")
                    open.lastOrNull()?.text?.append(xml, at + CDATA_START, end)
                    at = end + 3
                }
                xml.startsWith("<?", at) -> skipPast("?>")
                xml.startsWith("<!", at) -> throw DavFormatException("Document types are not read")
                xml.startsWith("</", at) -> {
                    val end = xml.indexOf('>', at).orFail("tag without its end")
                    val element = open.removeLastOrNull()
                    if (element == null || element.tag != xml.substring(at + 2, end).trim()) {
                        throw DavFormatException("</${xml.substring(at + 2, end)}> closes nothing")
                    }
                    at = end + 1
                    element.close(open)?.let { return it }
                }
                else -> {
                    val (element, selfClosed) = readTag(open.lastOrNull()?.scope.orEmpty())
                    if (selfClosed) element.close(open)?.let { return it } else open.addLast(element)
                }
            }
        }
        throw DavFormatException(if (open.isEmpty()) "No XML" else "<${open.last().tag}> is not closed")
    }

    /** Puts the element inside the one that holds it, or gives it back if it was the first. */
    private fun Open.close(open: ArrayDeque<Open>): DavElement? {
        val element = DavElement(namespace, name, attributes, children, text.toString().trim())
        val parent = open.lastOrNull() ?: return element
        parent.children += element
        return null
    }

    private fun readTag(outer: Map<String, String>): Pair<Open, Boolean> {
        at++
        val tag = readName()
        val attributes = mutableMapOf<String, String>()
        while (true) {
            skipSpaces()
            when {
                at >= xml.length -> throw DavFormatException("<$tag has no end")
                xml[at] == '>' -> { at++; return open(tag, attributes, outer) to false }
                xml.startsWith("/>", at) -> { at += 2; return open(tag, attributes, outer) to true }
                else -> {
                    val name = readName()
                    skipSpaces()
                    if (xml.getOrNull(at) != '=') throw DavFormatException("$name has no value in <$tag")
                    at++
                    skipSpaces()
                    val quote = xml.getOrNull(at)
                    if (quote != '"' && quote != '\'') throw DavFormatException("$name has no quotes in <$tag")
                    val end = xml.indexOf(quote, at + 1).orFail("$name has no end in <$tag")
                    attributes[name] = unescape(xml.substring(at + 1, end))
                    at = end + 1
                }
            }
        }
    }

    private fun open(tag: String, attributes: Map<String, String>, outer: Map<String, String>): Open {
        val declared = attributes.filterKeys { it == "xmlns" || it.startsWith("xmlns:") }
        val scope = if (declared.isEmpty()) outer else {
            outer + declared.mapKeys { it.key.substringAfter(':', missingDelimiterValue = "") }
        }
        return Open(
            tag = tag,
            namespace = scope[tag.substringBefore(':', missingDelimiterValue = "")].orEmpty(),
            name = tag.substringAfter(':'),
            attributes = attributes - declared.keys,
            scope = scope
        )
    }

    private fun readName(): String {
        val start = at
        while (at < xml.length && !xml[at].isWhitespace() && xml[at] !in "=/>") at++
        if (at == start) throw DavFormatException("A name was expected at $start")
        return xml.substring(start, at)
    }

    private fun skipSpaces() {
        while (at < xml.length && xml[at].isWhitespace()) at++
    }

    private fun skipPast(end: String) {
        at = xml.indexOf(end, at).orFail("$end was expected") + end.length
    }

    private fun Int.orFail(why: String): Int = if (this < 0) throw DavFormatException(why) else this

    private fun unescape(text: String): String {
        if ('&' !in text) return text
        val out = StringBuilder(text.length)
        var i = 0
        while (i < text.length) {
            val end = if (text[i] == '&') text.indexOf(';', i) else -1
            val code = if (end > 0) entity(text.substring(i + 1, end)) else null
            if (code == null) {
                out.append(text[i++])
            } else {
                out.append(code)
                i = end + 1
            }
        }
        return out.toString()
    }

    private fun entity(name: String): String? = when (name) {
        "lt" -> "<"
        "gt" -> ">"
        "amp" -> "&"
        "quot" -> "\""
        "apos" -> "'"
        else -> when {
            name.startsWith("#x") -> name.drop(2).toIntOrNull(radix = 16)
            name.startsWith("#") -> name.drop(1).toIntOrNull()
            else -> null
        }?.let(::codePoint)
    }

    private fun codePoint(code: Int): String? = when (code) {
        in 0..0xFFFF -> Char(code).toString()
        in 0x10000..0x10FFFF -> {
            val rest = code - 0x10000
            charArrayOf(Char(0xD800 + (rest shr 10)), Char(0xDC00 + (rest and 0x3FF))).concatToString()
        }
        else -> null
    }

    private companion object {
        const val CDATA_START = 9
    }
}
