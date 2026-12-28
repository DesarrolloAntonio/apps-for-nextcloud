package com.desarrollodroide.nextcloudapps.network.dav

import io.ktor.http.decodeURLPart

/** An entry of a folder: its path, decoded and without the slash at the end, and its properties by their name. */
internal data class DavEntry(val path: String, val properties: Map<String, String>, val isFolder: Boolean) {
    val name: String get() = path.substringAfterLast('/')
}

/** What is in a folder of files, and the folder itself. The names that are asked for do not repeat between namespaces. */
internal fun DavMultistatus.toListing(): List<DavEntry> = responses.map { response ->
    DavEntry(
        path = response.path.trimEnd('/').decodeURLPart(),
        properties = response.properties.values.filter { it.text.isNotEmpty() }.associate { it.name to it.text },
        isFolder = response.property(DavNames.RESOURCE_TYPE)?.child(DavNames.COLLECTION) != null
    )
}
