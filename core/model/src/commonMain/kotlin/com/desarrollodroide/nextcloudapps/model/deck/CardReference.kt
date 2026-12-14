package com.desarrollodroide.nextcloudapps.model.deck

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/**
 * The link a card carries, already resolved by the server.
 *
 * @param title the page title, the one the web shows **instead of** the bare URL.
 * @param description the summary, if there is one.
 * @param imageUrl the thumbnail (`open-graph` calls it `thumb`), if there is one.
 * @param link the URL opened on tap.
 */
data class CardReference(
    val title: String,
    val description: String?,
    val imageUrl: String?,
    val link: String
)

private val lenientJson = Json { ignoreUnknownKeys = true; isLenient = true }

/**
 * Reads the `referenceData` of a card.
 *
 * The server serializes an `OCP\Collaboration\Reference\Reference`, which has four keys:
 * `richObjectType`, `richObject`, `openGraphObject` and `accessible`.
 *
 * **`openGraphObject` wins**, and `richObject` is only plan B. Both carry the same when the link is
 * a normal web page (`richObjectType = "open-graph"`), but `richObject` **changes shape depending
 * on the type**: if the card points to another Deck card, a file or a Talk room, it holds the
 * fields of that type and may have no `name` or `link`. `openGraphObject` is always filled by the
 * `Reference` class, so it is the only one with the same shape for everything. The web does the
 * same: the title comes from `referenceData.openGraphObject.name` (`CardItem.vue:158`).
 *
 * Only what is drawn is taken here; the rest is ignored, and **anything odd returns `null`**
 * instead of crashing: it is a field filled by a foreign server with data from a foreign web page,
 * so nothing can be taken for granted.
 *
 * From Swift: `CardReferenceKt.cardReferenceOf(referenceData:)`.
 */
fun cardReferenceOf(referenceData: String?): CardReference? {
    if (referenceData.isNullOrBlank()) return null

    return try {
        val root = lenientJson.parseToJsonElement(referenceData) as? JsonObject ?: return null
        val openGraph = root["openGraphObject"] as? JsonObject
        val rich = root["richObject"] as? JsonObject
        if (openGraph == null && rich == null) return null

        // Field by field, not the whole object: an `openGraphObject` that lacks the thumbnail must
        // not discard the one that `richObject` does carry.
        fun field(name: String): String? =
            openGraph.stringOrNull(name) ?: rich.stringOrNull(name)

        // Without a link there is no reference to draw; without a name it improves nothing over the URL.
        val link = field("link") ?: return null
        // On Nextcloud 35, for a Deck card `openGraphObject.name` is the URL itself; the real title is
        // in `richObject.card.title` (what the web draws).
        val cardTitle = if ((root["richObjectType"] as? JsonPrimitive)?.contentOrNullSafe() == "deck-card") {
            (rich?.get("card") as? JsonObject).stringOrNull("title")
        } else {
            null
        }
        val title = cardTitle ?: field("name") ?: return null

        CardReference(
            title = title,
            description = field("description"),
            imageUrl = field("thumb"),
            link = link
        )
    } catch (e: Exception) {
        null
    }
}

/** The field as text, or `null` if it is missing, is not a primitive or is empty. */
private fun JsonObject?.stringOrNull(name: String): String? =
    (this?.get(name) as? JsonPrimitive)?.contentOrNullSafe()?.takeIf { it.isNotBlank() }

/**
 * `contentOrNull` blows up if the primitive is not a string (a number, for example), and
 * `JsonNull.content` returns the string `"null"`, which drawn in the UI is worse than drawing nothing.
 */
private fun JsonPrimitive.contentOrNullSafe(): String? =
    if (this is JsonNull) null else try { content } catch (e: Exception) { null }

/**
 * The title to show for [card].
 *
 * If the title is **only a URL** and the server has resolved the link, the page title is shown,
 * which is what the web does. If the user wrote a real title, that one wins: what they typed is
 * not overwritten.
 */
fun displayTitleOf(card: Card): String {
    if (!card.title.isUrlOnly()) return card.title
    return cardReferenceOf(card.referenceData)?.title ?: card.title
}

/**
 * The URL the card carries, if it carries one.
 *
 * It comes from the link the server resolved or, if it did not resolve it, from the title itself
 * when it is only a URL. The web marks these cards with a link icon, and does so **even when the
 * title was not resolved**: bare-URL cards show the icon too.
 */
fun cardLinkOf(card: Card): String? =
    cardReferenceOf(card.referenceData)?.link
        ?: card.title.takeIf { it.isUrlOnly() }?.trim()

/** A single URL and nothing else: no text before it, none after. */
fun String.isUrlOnly(): Boolean {
    val t = trim()
    if (t.isEmpty() || t.any { it.isWhitespace() }) return false
    return t.startsWith("http://", ignoreCase = true) || t.startsWith("https://", ignoreCase = true)
}
