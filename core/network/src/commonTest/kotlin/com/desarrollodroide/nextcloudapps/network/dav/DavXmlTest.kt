package com.desarrollodroide.nextcloudapps.network.dav

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertTrue

class DavXmlTest {

    @Test
    fun `the prefixes are the ones the server chooses`() {
        val usual = parseDavXml("""<d:a xmlns:d="DAV:"><d:b>1</d:b></d:a>""")
        val other = parseDavXml("""<x:a xmlns:x="DAV:"><x:b>1</x:b></x:a>""")
        val none = parseDavXml("""<a xmlns="DAV:"><b>1</b></a>""")

        assertEquals(usual, other)
        assertEquals(usual, none)
    }

    @Test
    fun `a namespace declared inside an element is not known outside`() {
        val root = parseDavXml("""<d:a xmlns:d="DAV:"><c:b xmlns:c="urn:one"/><c:b xmlns:c="urn:two"/></d:a>""")

        assertEquals(listOf("urn:one", "urn:two"), root.children.map { it.namespace })
    }

    @Test
    fun `entities and character codes are read`() {
        val root = parseDavXml("""<a>&lt;b&gt; &amp;amp; &quot;c&quot; &apos;d&apos; &#241; &#xF1; &#128512;</a>""")

        assertEquals("<b> &amp; \"c\" 'd' ñ ñ 😀", root.text)
    }

    @Test
    fun `a CDATA block and a comment are text and nothing`() {
        assertEquals("a <b> c", parseDavXml("<a>a <!-- <no> --><![CDATA[<b>]]> c</a>").text)
    }

    @Test
    fun `an attribute may hold a greater than sign`() {
        val root = parseDavXml("""<a b="1 > 0" c='"'/>""")

        assertEquals("1 > 0", root.attribute("b"))
        assertEquals("\"", root.attribute("c"))
    }

    @Test
    fun `an answer cut halfway is an error and not half an answer`() {
        // Half a list of changes with its token would leave out the rest for good.
        assertFailsWith<DavFormatException> { parseDavXml(DavSamples.CHANGES.substringBeforeLast("</d:response>")) }
        assertFailsWith<DavFormatException> { parseDavXml("<html><body>Maintenance</p></html>") }
        assertFailsWith<DavFormatException> { parseDavXml("") }
    }

    @Test
    fun `the answer about changes brings them and the next token`() {
        val answer = parseMultistatus(DavSamples.CHANGES)

        assertEquals("http://sabre.io/ns/sync/4", answer.syncToken)
        assertEquals(2, answer.responses.size)
        val first = answer.responses.first()
        assertEquals("/remote.php/dav/calendars/ana/home/0f1e2d3c-0000-4000-8000-000000000001.ics", first.path)
        assertEquals("\"593e899dca45c4b99bbafc8dde5dd3e4\"", first.text(DavNames.ETAG))
        assertNull(first.status)
    }

    @Test
    fun `a path that is gone says so by itself`() {
        val answer = parseMultistatus(DavSamples.CHANGES_DELETED_AND_BACK)

        assertEquals(listOf<Int?>(404, 404), answer.responses.map { it.status })
    }

    @Test
    fun `a property the server does not have is not a property`() {
        val answer = parseMultistatus(
            """<d:multistatus xmlns:d="DAV:"><d:response><d:href>/a</d:href>
               <d:propstat><d:prop><d:displayname>A</d:displayname></d:prop>
                   <d:status>HTTP/1.1 200 OK</d:status></d:propstat>
               <d:propstat><d:prop><d:sync-token/></d:prop><d:status>HTTP/1.1 404 Not Found</d:status></d:propstat>
               </d:response></d:multistatus>"""
        )

        val response = answer.responses.single()
        assertEquals("A", response.text(DavNames.DISPLAY_NAME))
        assertNull(response.property(DavNames.SYNC_TOKEN))
    }

    @Test
    fun `a full address is left in its path`() {
        val answer = parseMultistatus(
            """<d:multistatus xmlns:d="DAV:"><d:response><d:href>https://cloud.example.com/nc/a%20b/</d:href>
               <d:status>HTTP/1.1 404 Not Found</d:status></d:response></d:multistatus>"""
        )

        assertEquals("/nc/a%20b/", answer.responses.single().path)
    }

    @Test
    fun `hundreds of tasks are read`() {
        // With regular expressions this overflows the stack or takes seconds.
        val one = """<d:response><d:href>/a.ics</d:href><d:propstat><d:prop><d:getetag>"1"</d:getetag></d:prop>
            <d:status>HTTP/1.1 200 OK</d:status></d:propstat></d:response>"""

        val answer = parseMultistatus("<d:multistatus xmlns:d=\"DAV:\">" + one.repeat(3_000) + "</d:multistatus>")

        assertEquals(3_000, answer.responses.size)
        assertTrue(answer.responses.all { it.text(DavNames.ETAG) == "\"1\"" })
    }
}
