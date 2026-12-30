package com.desarrollodroide.nextcloudapps.common.utils

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** See the KDoc of `decodeEntities`. */
class HtmlUtilsTest {

    @Test
    fun `a quote with a padding zero is decoded too`() {
        // Feeds write the apostrophe both as `&#39;` and as `&#039;`: a literal list of entities would miss one
        // of the two and show it as is.
        assertEquals(
            "Marvel's Wolverine",
            HtmlUtils.decodeHtmlEntities("Marvel&#039;s Wolverine")
        )
        assertEquals("Marvel's", HtmlUtils.decodeHtmlEntities("Marvel&#39;s"))
    }

    @Test
    fun `the numeric entities feeds usually send`() {
        // Typographic quote, em dash and ellipsis: everyday RSS content.
        // Note: `&#8217;` is U+2019 (’), NOT the straight apostrophe — do not "fix" it to ' .
        assertEquals("it’s", HtmlUtils.decodeHtmlEntities("it&#8217;s"))
        assertEquals("a—b", HtmlUtils.decodeHtmlEntities("a&#8212;b"))
        assertEquals("y…", HtmlUtils.decodeHtmlEntities("y&#8230;"))
        // Hexadecimal, lowercase and uppercase — the same U+2019.
        assertEquals("it’s", HtmlUtils.decodeHtmlEntities("it&#x2019;s"))
        assertEquals("it’s", HtmlUtils.decodeHtmlEntities("it&#X2019;s"))
    }

    @Test
    fun `an emoji outside the BMP comes out whole`() {
        assertEquals("🎉", HtmlUtils.decodeHtmlEntities("&#127881;"))
    }

    @Test
    fun `named entities still work`() {
        assertEquals(
            "a & b < c > d \"e\" 'f' g",
            HtmlUtils.decodeHtmlEntities("a &amp; b &lt; c &gt; d &quot;e&quot; &apos;f&apos;&nbsp;g")
        )
    }

    @Test
    fun `the letters and signs that have a name`() {
        fun assertReads(text: String, html: String) = assertEquals(text, HtmlUtils.decodeHtmlEntities(html))

        assertReads("El Niño llegará a Perú", "El Ni&ntilde;o llegar&aacute; a Per&uacute;")
        assertReads("Ñ É ü ß ÿ ¡ ¿", "&Ntilde; &Eacute; &uuml; &szlig; &yuml; &iexcl; &iquest;")
        assertReads("“a” ‘b’ «c» – …", "&ldquo;a&rdquo; &lsquo;b&rsquo; &laquo;c&raquo; &ndash; &hellip;")
        assertReads("5 € ™ Ω ♥", "5 &euro; &trade; &Omega; &hearts;")
        assertReads("&nothing; stays", "&nothing; stays")
    }

    @Test
    fun `an escaped amp is not decoded twice`() {
        // `&amp;#39;` is the TEXT "&#39;", not a quote. Decoding `&amp;` first would turn it into
        // `&#39;` and the next pass would make it "'", losing the original.
        assertEquals("&#39;", HtmlUtils.decodeHtmlEntities("&amp;#39;"))
        assertEquals("&eacute;", HtmlUtils.decodeHtmlEntities("&amp;eacute;"))
    }

    @Test
    fun `what is not an entity stays as it is`() {
        // The negative counterpart: the regular expression must not eat normal text.
        assertEquals("100% & #39 no semicolon", HtmlUtils.decodeHtmlEntities("100% &amp; #39 no semicolon"))
        assertEquals("&#;", HtmlUtils.decodeHtmlEntities("&#;"))
    }

    // --- http images that iOS would not even request (ATS) ---

    @Test
    fun `an http image is upgraded to https`() {
        assertEquals(
            "https://www.example.com/foto.jpg",
            HtmlUtils.upgradeToHttps("http://www.example.com/foto.jpg")
        )
    }

    @Test
    fun `what is already https or is not http stays the same`() {
        // Without this counterpart "upgrades the scheme" cannot be told from "always returns https".
        assertEquals("https://a.com/f.jpg", HtmlUtils.upgradeToHttps("https://a.com/f.jpg"))
        assertEquals("data:image/png;base64,AAA", HtmlUtils.upgradeToHttps("data:image/png;base64,AAA"))
        assertEquals("/relative/f.jpg", HtmlUtils.upgradeToHttps("/relative/f.jpg"))
        assertEquals(null, HtmlUtils.upgradeToHttps(null))
    }

    @Test
    fun `a local network host is left on http`() {
        // There can be no public certificate there: upgrading would break on Android what shows today.
        assertEquals("http://192.168.1.50/f.jpg", HtmlUtils.upgradeToHttps("http://192.168.1.50/f.jpg"))
        assertEquals("http://10.0.0.8:8080/f.jpg", HtmlUtils.upgradeToHttps("http://10.0.0.8:8080/f.jpg"))
        assertEquals("http://172.20.1.1/f.jpg", HtmlUtils.upgradeToHttps("http://172.20.1.1/f.jpg"))
        assertEquals("http://localhost/f.jpg", HtmlUtils.upgradeToHttps("http://localhost/f.jpg"))
        assertEquals("http://nas.local/f.jpg", HtmlUtils.upgradeToHttps("http://nas.local/f.jpg"))
        // …but a public IP is upgraded: the private 172 range is only 16-31.
        assertEquals("https://172.32.1.1/f.jpg", HtmlUtils.upgradeToHttps("http://172.32.1.1/f.jpg"))
    }

    @Test
    fun `in an HTML body the src is upgraded and the rest is untouched`() {
        // Some feeds write `src` over http and `srcset` over https in the same `img`.
        val html = """<img decoding="async" src="http://example.com/a.jpg" alt="X" """ +
            """srcset="https://example.com/a.jpg 663w"><a href="http://example.com/post">ver</a>"""
        val out = HtmlUtils.upgradeHtmlImagesToHttps(html)!!

        assertTrue(out.contains("""src="https://example.com/a.jpg""""), "the src had to be upgraded")
        assertTrue(out.contains("""alt="X""""), "the rest of the tag must not be lost")
        assertTrue(
            out.contains("""href="http://example.com/post""""),
            "a normal link is not an image: it stays as it is"
        )
    }

    @Test
    fun `a tag cut at the end of the body does not show in the preview`() {
        // The list carries the body cut to 500 characters.
        val cut = "<p>Seagate combines a <a href=\"x\">disk</a> with <a target=\"_blank\" rel=\"noref"
        assertEquals("Seagate combines a disk with", HtmlUtils.stripHtmlTagsForPreview(cut))
    }

    @Test
    fun `a stray less-than sign in the text does not swallow the rest`() {
        // Negative counterpart: a `<` in the text itself arrives escaped (`&lt;`) and is decoded
        // after the tags are stripped, so the cut does not take the rest of the sentence.
        assertEquals("if a < b then yes", HtmlUtils.stripHtmlTagsForPreview("if a &lt; b then yes"))
    }

    @Test
    fun `an entity cut at the end of the body does not show in the preview`() {
        // "arrival of 'GTA VI&" with the ampersand dangling.
        val cut = "<p>A few days left for the arrival of &#039;<a href=\"x\">GTA VI&#03"
        assertEquals("A few days left for the arrival of 'GTA VI", HtmlUtils.stripHtmlTagsForPreview(cut))
    }

    @Test
    fun `a complete entity at the end is decoded`() {
        // Counterpart: one that arrives whole is not removed, it is decoded.
        assertEquals("bread & wine", HtmlUtils.stripHtmlTagsForPreview("bread &amp; wine"))
        assertEquals("GTA VI'", HtmlUtils.stripHtmlTagsForPreview("GTA VI&#039;"))
    }
}
