package com.desarrollodroide.nextcloudapps.model.deck

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/**
 * El enlace que lleva una tarjeta, ya resuelto por el servidor.
 *
 * @param title el título de la página — el que la web enseña **en vez de** la URL pelada.
 * @param description el resumen, si lo hay.
 * @param imageUrl la miniatura (`open-graph` la llama `thumb`), si la hay.
 * @param link la URL a la que se va al tocar.
 */
data class CardReference(
    val title: String,
    val description: String?,
    val imageUrl: String?,
    val link: String
)

private val lenientJson = Json { ignoreUnknownKeys = true; isLenient = true }

/**
 * Lee el `referenceData` de una tarjeta.
 *
 * El servidor serializa un `OCP\Collaboration\Reference\Reference`, que son cuatro claves:
 * `richObjectType`, `richObject`, `openGraphObject` y `accessible`.
 *
 * **Manda `openGraphObject`**, y `richObject` es sólo el plan B. Los dos llevan lo mismo cuando el
 * enlace es una web normal (`richObjectType = "open-graph"`), pero `richObject` **cambia de forma
 * según el tipo**: si la tarjeta apunta a otra tarjeta de Deck, a un fichero o a una sala de Talk,
 * ahí van los campos de ese tipo y puede no haber `name` ni `link`. `openGraphObject` lo rellena
 * siempre la clase `Reference`, así que es el único que tiene la misma forma para todo. La web hace
 * lo mismo: el título sale de `referenceData.openGraphObject.name` (`CardItem.vue:158`).
 *
 * Aquí sólo se saca lo que se pinta; lo demás se ignora, y **cualquier cosa rara devuelve `null`**
 * en vez de reventar: es un campo que llena un servidor ajeno con datos de una web ajena, así que
 * no se puede dar nada por hecho.
 *
 * Desde Swift: `CardReferenceKt.cardReferenceOf(referenceData:)`.
 */
fun cardReferenceOf(referenceData: String?): CardReference? {
    if (referenceData.isNullOrBlank()) return null

    return try {
        val root = lenientJson.parseToJsonElement(referenceData) as? JsonObject ?: return null
        val openGraph = root["openGraphObject"] as? JsonObject
        val rich = root["richObject"] as? JsonObject
        if (openGraph == null && rich == null) return null

        // Campo a campo, no el objeto entero: un `openGraphObject` al que le falte la miniatura no
        // debe tirar por tierra la que sí trae `richObject`.
        fun field(name: String): String? =
            openGraph.stringOrNull(name) ?: rich.stringOrNull(name)

        // Sin enlace no hay referencia que pintar; sin nombre no mejora nada sobre la URL.
        val link = field("link") ?: return null
        // Autopass 2026-10-07 (Nextcloud 35): para una tarjeta de Deck `openGraphObject.name` es
        // la propia URL; el título de verdad va en `richObject.card.title` (lo que pinta la web).
        val tituloDeTarjeta = if ((root["richObjectType"] as? JsonPrimitive)?.contentOrNullSafe() == "deck-card") {
            (rich?.get("card") as? JsonObject).stringOrNull("title")
        } else {
            null
        }
        val title = tituloDeTarjeta ?: field("name") ?: return null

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

/** El campo como texto, o `null` si no está, no es un primitivo o viene vacío. */
private fun JsonObject?.stringOrNull(name: String): String? =
    (this?.get(name) as? JsonPrimitive)?.contentOrNullSafe()?.takeIf { it.isNotBlank() }

/**
 * `contentOrNull` peta si el primitivo no es string (un número, por ejemplo), y `JsonNull.content`
 * devuelve la cadena `"null"` — que pintada en la UI queda peor que no pintar nada.
 */
private fun JsonPrimitive.contentOrNullSafe(): String? =
    if (this is JsonNull) null else try { content } catch (e: Exception) { null }

/**
 * El título que hay que enseñar para [card].
 *
 * Si el título es **sólo una URL** y el servidor ha resuelto el enlace, se enseña el título de la
 * página, que es lo que hace la web. Si el usuario ha escrito un título de verdad, ese manda: no se
 * le pisa lo que ha puesto.
 */
fun displayTitleOf(card: Card): String {
    if (!card.title.isUrlOnly()) return card.title
    return cardReferenceOf(card.referenceData)?.title ?: card.title
}

/**
 * La URL que lleva la tarjeta, si lleva alguna.
 *
 * Sale del enlace que ha resuelto el servidor o, si no lo ha resuelto, del propio título cuando es
 * sólo una URL. La web marca estas tarjetas con un icono de enlace, y lo hace **aunque no haya
 * resuelto el título**: en el tablero de Antonio se ven varias con la URL pelada y su iconito.
 */
fun cardLinkOf(card: Card): String? =
    cardReferenceOf(card.referenceData)?.link
        ?: card.title.takeIf { it.isUrlOnly() }?.trim()

/** Una única URL y nada más: ni texto delante, ni detrás. */
fun String.isUrlOnly(): Boolean {
    val t = trim()
    if (t.isEmpty() || t.any { it.isWhitespace() }) return false
    return t.startsWith("http://", ignoreCase = true) || t.startsWith("https://", ignoreCase = true)
}
