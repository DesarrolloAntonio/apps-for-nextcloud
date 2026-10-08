package com.desarrollodroide.nextcloudapps.model.deck

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/**
 * QA 2026-08-13. En la web, una tarjeta cuyo título es una URL se ve con el título de la página;
 * en la app se veía la URL pelada. El dato venía del servidor desde siempre (`referenceData`), pero
 * el mapper lo tiraba.
 *
 * Lo que se parsea aquí lo rellena un servidor ajeno con datos de **una web ajena**, así que la
 * regla es: si algo no cuadra, `null` — nunca una excepción.
 */
class CardReferenceTest {

    /** Lo que manda Deck de verdad, recortado a lo que se pinta. */
    private val openGraph = """
        {"richObjectType":"open-graph","richObject":{
          "id":"1","name":"GitHub - diegosouzapw/OmniRoute: Never stop coding",
          "description":"Free MIT AI gateway: one endpoint, 330+ providers",
          "thumb":"https://opengraph.githubassets.com/abc.png",
          "link":"https://github.com/diegosouzapw/OmniRoute"}}
    """.trimIndent()

    // ── De dónde se leen los campos ───────────────────────────────────────
    // El servidor manda las dos claves. Con un enlace web normal llevan lo mismo, pero `richObject`
    // cambia de forma según `richObjectType` mientras que `openGraphObject` lo rellena siempre la
    // clase `Reference`. Manda ése, como en la web.

    @Test
    fun `manda openGraphObject cuando las dos claves discrepan`() {
        val ref = cardReferenceOf(
            """
            {"richObjectType":"open-graph",
             "richObject":{"name":"el de richObject","link":"https://rich.example"},
             "openGraphObject":{"name":"el de openGraph","link":"https://og.example"}}
            """.trimIndent()
        )!!

        assertEquals("el de openGraph", ref.title)
        assertEquals("https://og.example", ref.link)
    }

    @Test
    fun `un enlace que NO es open-graph se resuelve igual`() {
        // La pareja que justifica el cambio: apuntando a otra tarjeta de Deck, `richObject` lleva
        // los campos de ese tipo —sin `name` ni `link`— y antes esto devolvía null, así que se veía
        // la URL pelada y sin icono. `openGraphObject` sí los trae siempre.
        val ref = cardReferenceOf(
            """
            {"richObjectType":"deck-card",
             "richObject":{"id":42,"boardname":"Development","stackname":"A revisar"},
             "openGraphObject":{"id":"42","name":"Revisar el parser",
                                "link":"https://nube/index.php/apps/deck/card/42"}}
            """.trimIndent()
        )!!

        assertEquals("Revisar el parser", ref.title)
        assertEquals("https://nube/index.php/apps/deck/card/42", ref.link)
    }

    @Test
    fun `una tarjeta que enlaza a otra tarjeta de Deck enseña su titulo y no la URL`() {
        // Autopass 2026-10-07, medido contra el NAS (Nextcloud 35): para `deck-card` el servidor
        // NO rellena `openGraphObject.name` con el título: pone la propia URL. El título está en
        // `richObject.card.title`. Se veía la URL pelada (TESTING_PENDING, CARD-10).
        val ref = cardReferenceOf(
            """
            {"richObjectType":"deck-card",
             "richObject":{"id":"279/1053","card":{"id":1053,"title":"QA_K1","stackId":426},
                           "board":{"id":279,"title":"QA_AP_DeckRen"},"stack":{"id":426,"title":"QA_S1"}},
             "openGraphObject":{"id":"https://nube/index.php/apps/deck/board/279/card/1053",
                                "name":"https://nube/index.php/apps/deck/board/279/card/1053",
                                "description":null,"thumb":null,
                                "link":"https://nube/index.php/apps/deck/board/279/card/1053"}}
            """.trimIndent()
        )!!

        assertEquals("QA_K1", ref.title)
        assertEquals("https://nube/index.php/apps/deck/board/279/card/1053", ref.link)
    }

    @Test
    fun `sin openGraphObject se cae a richObject`() {
        // El plan B: es lo que se leía hasta ahora, no puede dejar de funcionar.
        assertEquals(
            "GitHub - diegosouzapw/OmniRoute: Never stop coding",
            cardReferenceOf(openGraph)?.title
        )
    }

    @Test
    fun `se completa campo a campo entre las dos claves`() {
        // Un `openGraphObject` sin miniatura no puede tirar por tierra la que sí trae `richObject`
        // (que es de donde la saca la web para las portadas, `CardCover.vue`).
        val ref = cardReferenceOf(
            """
            {"richObject":{"name":"x","link":"https://x.example","thumb":"https://x.example/t.png"},
             "openGraphObject":{"name":"Título bueno","link":"https://x.example"}}
            """.trimIndent()
        )!!

        assertEquals("Título bueno", ref.title)
        assertEquals("https://x.example/t.png", ref.imageUrl)
    }

    @Test
    fun `un null de JSON no se cuela como la cadena null`() {
        // `JsonNull.content` vale "null": pintado en la UI queda peor que no pintar nada.
        val ref = cardReferenceOf(
            """{"openGraphObject":{"name":"Algo","link":"https://x.example",
                "description":null,"thumb":null}}"""
        )!!

        assertNull(ref.description)
        assertNull(ref.imageUrl)
    }

    @Test
    fun `saca titulo descripcion miniatura y enlace`() {
        val ref = cardReferenceOf(openGraph)!!

        assertEquals("GitHub - diegosouzapw/OmniRoute: Never stop coding", ref.title)
        assertEquals("Free MIT AI gateway: one endpoint, 330+ providers", ref.description)
        assertEquals("https://opengraph.githubassets.com/abc.png", ref.imageUrl)
        assertEquals("https://github.com/diegosouzapw/OmniRoute", ref.link)
    }

    @Test
    fun `lo que no se puede pintar da null en vez de reventar`() {
        assertNull(cardReferenceOf(null))
        assertNull(cardReferenceOf(""))
        assertNull(cardReferenceOf("no soy json"), "el campo también llega como texto suelto")
        assertNull(cardReferenceOf("""{"richObjectType":"open-graph"}"""), "sin richObject")
        assertNull(
            cardReferenceOf("""{"richObject":{"name":"Algo"}}"""),
            "sin enlace no hay nada que abrir"
        )
        assertNull(
            cardReferenceOf("""{"richObject":{"link":"https://x.com"}}"""),
            "sin nombre no mejora en nada a la URL"
        )
    }

    @Test
    fun `un campo que no es texto no tumba el parseo`() {
        // `thumb` numérico: raro, pero lo llena un tercero. El resto tiene que sobrevivir.
        val ref = cardReferenceOf(
            """{"richObject":{"name":"Titulo","link":"https://x.com","thumb":123}}"""
        )
        assertEquals("Titulo", ref?.title)
    }

    // ── El título que se acaba enseñando ──────────────────────────────────

    private fun card(title: String, reference: String? = null) = Card(
        id = 1, title = title, stackId = 1, lastModified = 0L, createdAt = 0L,
        owner = "u", referenceData = reference
    )

    @Test
    fun `si el titulo es solo una URL se enseña el de la pagina`() {
        assertEquals(
            "GitHub - diegosouzapw/OmniRoute: Never stop coding",
            displayTitleOf(card("https://github.com/diegosouzapw/OmniRoute", openGraph))
        )
    }

    @Test
    fun `un titulo escrito por el usuario NO se pisa`() {
        // La pareja que importa: resolver el enlace no puede tragarse lo que ha escrito alguien.
        assertEquals("Mirar esto", displayTitleOf(card("Mirar esto", openGraph)))
        assertEquals(
            "Ver https://github.com/x",
            displayTitleOf(card("Ver https://github.com/x", openGraph)),
            "con texto alrededor ya no es «sólo una URL»"
        )
    }

    @Test
    fun `sin referencia resuelta se queda la URL`() {
        assertEquals("https://github.com/x", displayTitleOf(card("https://github.com/x")))
    }

    @Test
    fun `isUrlOnly no se cree cualquier cosa`() {
        assertEquals(true, "https://x.com".isUrlOnly())
        assertEquals(true, "  http://x.com  ".isUrlOnly(), "los espacios de fuera no cuentan")
        assertEquals(false, "".isUrlOnly())
        assertEquals(false, "x.com".isUrlOnly(), "sin esquema no lo tratamos como enlace")
        assertEquals(false, "https://x.com y algo".isUrlOnly())
    }

    // ── El icono de enlace que enseña la web ─────────────────────────────

    @Test
    fun `una tarjeta con enlace resuelto tiene link`() {
        assertEquals(
            "https://github.com/diegosouzapw/OmniRoute",
            cardLinkOf(card("https://github.com/diegosouzapw/OmniRoute", openGraph))
        )
    }

    @Test
    fun `sin resolver, el enlace sale del propio titulo`() {
        // Importa: en el tablero de Antonio la web marca con el iconito tarjetas cuyo título sigue
        // siendo la URL pelada, así que el icono NO puede depender de que se haya resuelto.
        assertEquals("https://github.com/x", cardLinkOf(card("https://github.com/x")))
    }

    @Test
    fun `una tarjeta normal no tiene enlace`() {
        // La pareja negativa: si esto devolviera algo, TODAS las tarjetas saldrían con el icono.
        assertNull(cardLinkOf(card("Mirar esto")))
        assertNull(cardLinkOf(card("Ver https://github.com/x")))
    }
}
