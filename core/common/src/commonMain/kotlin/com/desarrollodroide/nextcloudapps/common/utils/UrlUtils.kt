package com.desarrollodroide.nextcloudapps.common.utils

object UrlUtils {

    /** Scheme (optional), host or IPv6 in brackets, port and path. What a host may carry is for [isHostName]. */
    private val serverUrl = Regex(
        "^(?:https?://)?(\\[[0-9a-f:.]+]|[^\\s/?#@:\\[\\]]+)(?::([0-9]{1,5}))?(?:/.*)?$",
        RegexOption.IGNORE_CASE
    )

    fun normalize(url: String): String {
        val address = url.trim().trimEnd('/')
        val scheme = listOf("https://", "http://").firstOrNull { address.startsWith(it, ignoreCase = true) }
        return (scheme ?: "https://") + address.drop(scheme?.length ?: 0)
    }

    fun isValid(url: String): Boolean {
        val (host, port) = serverUrl.matchEntire(url.trim())?.destructured ?: return false
        return (host.startsWith('[') || isHostName(host)) && (port.isEmpty() || port.toInt() in 1..65535)
    }

    /** Wider than the standard: a server at home may be called `mi_nas`, and a domain may carry `ñ`. */
    private fun isHostName(host: String): Boolean = host.split('.').all { label ->
        label.isNotEmpty() && !label.startsWith('-') && !label.endsWith('-') &&
            label.all { it.isLetterOrDigit() || it in "-_" || it.code > 127 }
    }
}

fun String.normalizeServerUrl(): String = UrlUtils.normalize(this)
fun String.isValidServerUrl(): Boolean = UrlUtils.isValid(this)
