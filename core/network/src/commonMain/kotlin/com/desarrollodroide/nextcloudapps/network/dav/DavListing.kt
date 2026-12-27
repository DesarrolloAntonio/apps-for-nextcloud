package com.desarrollodroide.nextcloudapps.network.dav

import io.ktor.http.decodeURLPart

/** An entry of a folder: its path, decoded and without the slash at the end, and its properties by their name. */
internal data class DavEntry(val path: String, val properties: Map<String, String>, val isFolder: Boolean) {
    val name: String get() = path.substringAfterLast('/')
}

/**
 * Reads the answer of a `PROPFIND`: only the two shapes this app asks for, so without a library of XML. The prefixes of
 * the namespaces are the ones the server chooses, so they are ignored, and the names asked for do not repeat between them.
 */
internal fun parseDavListing(xml: String): List<DavEntry> =
    RESPONSE.findAll(xml).mapNotNull { response ->
        val body = response.groupValues[2]
        val href = textOf(body, "href") ?: return@mapNotNull null
        // The ones the server does not know come in a block of their own that says 404.
        val found = PROPSTAT.findAll(body).map { it.groupValues[2] }.filter { "404" !in textOf(it, "status").orEmpty() }
        val properties = found.flatMap { block -> PROPERTY.findAll(block).map { it.groupValues[2] to it.groupValues[3].unescaped() } }
        DavEntry(
            path = href.substringAfter("://").let { if (it == href) it else "/" + it.substringAfter('/') }
                .trimEnd('/').decodeURLPart(),
            properties = properties.toMap(),
            isFolder = found.any { COLLECTION.containsMatchIn(it) }
        )
    }.toList()

private fun textOf(xml: String, name: String): String? =
    Regex("""<(\w+:)?$name(?:\s[^>]*)?>([^<]*)</""").find(xml)?.groupValues?.get(2)?.trim()?.unescaped()

private fun String.unescaped(): String = replace("&lt;", "<").replace("&gt;", ">").replace("&quot;", "\"")
    .replace("&apos;", "'").replace("&#39;", "'").replace("&amp;", "&")

private val RESPONSE = Regex("""<(\w+:)?response(?:\s[^>]*)?>([\s\S]*?)</(\w+:)?response>""")
private val PROPSTAT = Regex("""<(\w+:)?propstat(?:\s[^>]*)?>([\s\S]*?)</(\w+:)?propstat>""")
private val PROPERTY = Regex("""<(\w+:)?([\w-]+)(?:\s[^>]*)?>([^<]+)</""")
private val COLLECTION = Regex("""<(\w+:)?collection(?:\s[^>]*)?/?>""")
