package com.desarrollodroide.nextcloudapps.model.deck

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/**
 * On the web, a card whose title is a URL shows the page title; the app used to show the bare URL.
 * The data always came from the server (`referenceData`), but the mapper dropped it.
 *
 * What is parsed here is filled by a foreign server with data from **a foreign web page**, so the
 * rule is: if something does not add up, `null`, never an exception.
 */
class CardReferenceTest {

    /** What Deck really sends, trimmed to what is drawn. */
    private val openGraph = """
        {"richObjectType":"open-graph","richObject":{
          "id":"1","name":"GitHub - diegosouzapw/OmniRoute: Never stop coding",
          "description":"Free MIT AI gateway: one endpoint, 330+ providers",
          "thumb":"https://opengraph.githubassets.com/abc.png",
          "link":"https://github.com/diegosouzapw/OmniRoute"}}
    """.trimIndent()

    // ── Where the fields are read from ───────────────────────────────────
    // The server sends both keys. With a normal web link they carry the same, but `richObject`
    // changes shape depending on `richObjectType` while `openGraphObject` is always filled by the
    // `Reference` class. That one wins, as on the web.

    @Test
    fun `openGraphObject wins when the two keys disagree`() {
        val ref = cardReferenceOf(
            """
            {"richObjectType":"open-graph",
             "richObject":{"name":"the one from richObject","link":"https://rich.example"},
             "openGraphObject":{"name":"the one from openGraph","link":"https://og.example"}}
            """.trimIndent()
        )!!

        assertEquals("the one from openGraph", ref.title)
        assertEquals("https://og.example", ref.link)
    }

    @Test
    fun `a link that is NOT open-graph resolves all the same`() {
        // The pair that justifies the change: pointing to another Deck card, `richObject` carries
        // the fields of that type (without `name` or `link`) and this used to return null, so the bare
        // URL was shown, without an icon. `openGraphObject` always has them.
        val ref = cardReferenceOf(
            """
            {"richObjectType":"deck-card",
             "richObject":{"id":42,"boardname":"Development","stackname":"To review"},
             "openGraphObject":{"id":"42","name":"Review the parser",
                                "link":"https://nube/index.php/apps/deck/card/42"}}
            """.trimIndent()
        )!!

        assertEquals("Review the parser", ref.title)
        assertEquals("https://nube/index.php/apps/deck/card/42", ref.link)
    }

    @Test
    fun `a card that links to another Deck card shows its title and not the URL`() {
        // On Nextcloud 35, for `deck-card` the server does NOT fill `openGraphObject.name` with the
        // title: it puts the URL itself. The title is in `richObject.card.title`. The bare URL was shown.
        val ref = cardReferenceOf(
            """
            {"richObjectType":"deck-card",
             "richObject":{"id":"279/1053","card":{"id":1053,"title":"Linked card","stackId":426},
                           "board":{"id":279,"title":"Linked board"},"stack":{"id":426,"title":"Linked list"}},
             "openGraphObject":{"id":"https://nube/index.php/apps/deck/board/279/card/1053",
                                "name":"https://nube/index.php/apps/deck/board/279/card/1053",
                                "description":null,"thumb":null,
                                "link":"https://nube/index.php/apps/deck/board/279/card/1053"}}
            """.trimIndent()
        )!!

        assertEquals("Linked card", ref.title)
        assertEquals("https://nube/index.php/apps/deck/board/279/card/1053", ref.link)
    }

    @Test
    fun `without openGraphObject it falls back to richObject`() {
        // Plan B: it is what was read until now, it cannot stop working.
        assertEquals(
            "GitHub - diegosouzapw/OmniRoute: Never stop coding",
            cardReferenceOf(openGraph)?.title
        )
    }

    @Test
    fun `fields are completed one by one across the two keys`() {
        // An `openGraphObject` without a thumbnail must not discard the one `richObject` does carry
        // (which is where the web takes it from for the covers, `CardCover.vue`).
        val ref = cardReferenceOf(
            """
            {"richObject":{"name":"x","link":"https://x.example","thumb":"https://x.example/t.png"},
             "openGraphObject":{"name":"Good title","link":"https://x.example"}}
            """.trimIndent()
        )!!

        assertEquals("Good title", ref.title)
        assertEquals("https://x.example/t.png", ref.imageUrl)
    }

    @Test
    fun `a JSON null does not sneak in as the string null`() {
        // `JsonNull.content` is "null": drawn in the UI it is worse than drawing nothing.
        val ref = cardReferenceOf(
            """{"openGraphObject":{"name":"Something","link":"https://x.example",
                "description":null,"thumb":null}}"""
        )!!

        assertNull(ref.description)
        assertNull(ref.imageUrl)
    }

    @Test
    fun `extracts title description thumbnail and link`() {
        val ref = cardReferenceOf(openGraph)!!

        assertEquals("GitHub - diegosouzapw/OmniRoute: Never stop coding", ref.title)
        assertEquals("Free MIT AI gateway: one endpoint, 330+ providers", ref.description)
        assertEquals("https://opengraph.githubassets.com/abc.png", ref.imageUrl)
        assertEquals("https://github.com/diegosouzapw/OmniRoute", ref.link)
    }

    @Test
    fun `what cannot be drawn gives null instead of crashing`() {
        assertNull(cardReferenceOf(null))
        assertNull(cardReferenceOf(""))
        assertNull(cardReferenceOf("i am not json"), "the field also arrives as loose text")
        assertNull(cardReferenceOf("""{"richObjectType":"open-graph"}"""), "without richObject")
        assertNull(
            cardReferenceOf("""{"richObject":{"name":"Something"}}"""),
            "without a link there is nothing to open"
        )
        assertNull(
            cardReferenceOf("""{"richObject":{"link":"https://x.com"}}"""),
            "without a name it does not improve on the URL"
        )
    }

    @Test
    fun `a field that is not text does not break the parsing`() {
        // A numeric `thumb`: odd, but a third party fills it. The rest has to survive.
        val ref = cardReferenceOf(
            """{"richObject":{"name":"Title","link":"https://x.com","thumb":123}}"""
        )
        assertEquals("Title", ref?.title)
    }

    // ── The title that ends up shown ─────────────────────────────────────

    private fun card(title: String, reference: String? = null) = Card(
        id = 1, title = title, stackId = 1, lastModified = 0L, createdAt = 0L,
        owner = "u", referenceData = reference
    )

    @Test
    fun `if the title is only a URL the page one is shown`() {
        assertEquals(
            "GitHub - diegosouzapw/OmniRoute: Never stop coding",
            displayTitleOf(card("https://github.com/diegosouzapw/OmniRoute", openGraph))
        )
    }

    @Test
    fun `a title written by the user is NOT overwritten`() {
        // The pair that matters: resolving the link must not swallow what someone wrote.
        assertEquals("Look at this", displayTitleOf(card("Look at this", openGraph)))
        assertEquals(
            "See https://github.com/x",
            displayTitleOf(card("See https://github.com/x", openGraph)),
            "with text around it it is no longer \"only a URL\""
        )
    }

    @Test
    fun `without a resolved reference the URL stays`() {
        assertEquals("https://github.com/x", displayTitleOf(card("https://github.com/x")))
    }

    @Test
    fun `isUrlOnly does not believe just anything`() {
        assertEquals(true, "https://x.com".isUrlOnly())
        assertEquals(true, "  http://x.com  ".isUrlOnly(), "outer spaces do not count")
        assertEquals(false, "".isUrlOnly())
        assertEquals(false, "x.com".isUrlOnly(), "without a scheme we do not treat it as a link")
        assertEquals(false, "https://x.com and something".isUrlOnly())
    }

    // ── The link icon the web shows ──────────────────────────────────────

    @Test
    fun `a card with a resolved link has link`() {
        assertEquals(
            "https://github.com/diegosouzapw/OmniRoute",
            cardLinkOf(card("https://github.com/diegosouzapw/OmniRoute", openGraph))
        )
    }

    @Test
    fun `unresolved - the link comes from the title itself`() {
        // It matters: on the web, cards whose title is still the bare URL get the link icon,
        // so the icon CANNOT depend on it having been resolved.
        assertEquals("https://github.com/x", cardLinkOf(card("https://github.com/x")))
    }

    @Test
    fun `a normal card has no link`() {
        // The negative pair: if this returned something, ALL the cards would get the icon.
        assertNull(cardLinkOf(card("Look at this")))
        assertNull(cardLinkOf(card("See https://github.com/x")))
    }
}
