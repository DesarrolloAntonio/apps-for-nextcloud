package com.desarrollodroide.nextcloudapps.model.tripbook

/** The ones whose name has [query] in it, in the same order; without a query, all of them. */
fun List<CollectionItem>.named(query: String): List<CollectionItem> {
    val wanted = query.trim().foldForSearch()
    return if (wanted.isEmpty()) this else filter { wanted in it.collection.name.foldForSearch() }
}

/** Lower case and without accents, as a person looks for a name: `avila` finds `Ávila`. */
fun String.foldForSearch(): String = buildString(length) {
    for (char in this@foldForSearch.lowercase()) append(FOLDED[char] ?: char)
}

private val FOLDED: Map<Char, String> = buildMap {
    fun put(plain: String, accented: String) = accented.forEach { put(it, plain) }
    put("a", "àáâãäåāăą")
    put("c", "çćĉċč")
    put("d", "ďđ")
    put("e", "èéêëēĕėęě")
    put("g", "ĝğġģ")
    put("h", "ĥħ")
    put("i", "ìíîïĩīĭįı")
    put("j", "ĵ")
    put("k", "ķ")
    put("l", "ĺļľŀł")
    put("n", "ñńņňŉ")
    put("o", "òóôõöøōŏő")
    put("r", "ŕŗř")
    put("s", "śŝşšș")
    put("t", "ţťŧț")
    put("u", "ùúûüũūŭůűų")
    put("w", "ŵ")
    put("y", "ýÿŷ")
    put("z", "źżž")
    put("ae", "æ")
    put("oe", "œ")
    put("ss", "ß")
}
