package com.desarrollodroide.nextcloudapps.feature.bookmarks.ui.components

/** The site of an address, as the cards say it: "example.com". */
internal fun domainOf(url: String): String =
    url.removePrefix("http://").removePrefix("https://").removePrefix("www.").substringBefore("/")

/** What stands for the icon of a site that has none. */
internal fun domainInitial(url: String): String = domainOf(url).firstOrNull()?.uppercase() ?: "B"
