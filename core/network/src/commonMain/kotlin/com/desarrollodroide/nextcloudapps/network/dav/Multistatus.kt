package com.desarrollodroide.nextcloudapps.network.dav

/** What a DAV server says about several paths at once. */
internal data class DavMultistatus(val responses: List<DavResponse>, val syncToken: String?)

/**
 * @property path as the server writes it, encoded and without the host.
 * @property status the one of the path itself, which only comes when there is nothing else to say about it: 404 if it
 * is gone, 507 if the answer was cut there.
 * @property properties the ones the server does have.
 */
internal data class DavResponse(
    val path: String,
    val status: Int?,
    val properties: Map<DavName, DavElement>
) {
    fun property(name: DavName): DavElement? = properties[name]

    fun text(name: DavName): String? = properties[name]?.text?.takeIf { it.isNotEmpty() }
}

internal fun parseMultistatus(xml: String): DavMultistatus {
    val root = parseDavXml(xml)
    if (!root.matches(MULTISTATUS)) throw DavFormatException("<${root.name}> is not a multistatus")
    return DavMultistatus(
        responses = root.childrenNamed(RESPONSE).mapNotNull { response ->
            val href = response.child(DavNames.HREF)?.text ?: return@mapNotNull null
            DavResponse(
                path = href.withoutHost(),
                status = response.child(STATUS)?.statusCode(),
                properties = response.childrenNamed(PROPSTAT)
                    .filter { block -> (block.child(STATUS)?.statusCode() ?: OK) in OK..299 }
                    .flatMap { block -> block.child(PROP)?.children.orEmpty() }
                    .associateBy { DavName(it.namespace, it.name) }
            )
        },
        syncToken = root.child(DavNames.SYNC_TOKEN)?.text?.takeIf { it.isNotEmpty() }
    )
}

internal fun String.withoutHost(): String {
    val afterScheme = substringAfter("://", missingDelimiterValue = "")
    return if (afterScheme.isEmpty()) this else "/" + afterScheme.substringAfter('/', missingDelimiterValue = "")
}

/** `HTTP/1.1 404 Not Found` */
private fun DavElement.statusCode(): Int? = text.split(' ').getOrNull(1)?.toIntOrNull()

private const val OK = 200
private val MULTISTATUS = DavName(DavNames.DAV, "multistatus")
private val RESPONSE = DavName(DavNames.DAV, "response")
private val PROPSTAT = DavName(DavNames.DAV, "propstat")
private val PROP = DavName(DavNames.DAV, "prop")
private val STATUS = DavName(DavNames.DAV, "status")
