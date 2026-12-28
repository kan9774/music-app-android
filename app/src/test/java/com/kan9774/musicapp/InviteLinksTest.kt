package com.kan9774.musicapp

import com.kan9774.musicapp.api.InviteLinks
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class InviteLinksTest {
    @Test
    fun parseDirectLinkReadsHostPortAndFragmentCode() {
        val link = InviteLinks.parse(
            "musicapp://invite?host=192.168.1.20&port=8787#abc-123_X"
        )
        assertNotNull(link)
        assertEquals("192.168.1.20", link!!.host)
        assertEquals(8787, link.port)
        assertEquals("abc-123_X", link.code)
    }

    @Test
    fun parseDirectLinkDecodesHostAndFragmentOnce() {
        val link = InviteLinks.parse(
            "musicapp://invite?host=pc%2Dlocal&port=9000#codigo%2Fcon%20espacio"
        )
        assertNotNull(link)
        assertEquals("pc-local", link!!.host)
        assertEquals(9000, link.port)
        assertEquals("codigo/con espacio", link.code)
    }

    @Test
    fun parseRejectsCodeInQueryOrMissingFragment() {
        assertNull(InviteLinks.parse("musicapp://invite?host=192.168.1.20&port=8787&code=abc"))
        assertNull(InviteLinks.parse("musicapp://invite?host=192.168.1.20&port=8787"))
        assertNull(InviteLinks.parse("musicapp://invite?host=192.168.1.20&port=8787#"))
        assertNull(InviteLinks.parse("musicapp://connect?host=192.168.1.20&token=x#abc"))
    }

    @Test
    fun parseRejectsInvalidHostOrPort() {
        assertNull(InviteLinks.parse("musicapp://invite?host=ftp://x&port=8787#abc"))
        assertNull(InviteLinks.parse("musicapp://invite?host=host%2Fcon%20ruta&port=8787#abc"))
        assertNull(InviteLinks.parse("musicapp://invite?host=192.168.1.20&port=0#abc"))
        assertNull(InviteLinks.parse("musicapp://invite?host=192.168.1.20&port=70000#abc"))
        assertNull(InviteLinks.parse(""))
    }

    @Test
    fun parsePageUrlAndExtractLinkFromHtml() {
        val page = InviteLinks.parsePageUrl("http://100.64.1.2:8787/invite")
        assertNotNull(page)
        assertEquals("100.64.1.2", page!!.host)
        assertEquals(8787, page.port)
        assertNull(InviteLinks.parsePageUrl("http://100.64.1.2:8787/otra"))

        val html = """
            <html><body>
            <a class="btn" href="musicapp://invite?host=100.64.1.2&amp;port=8787#cod-1">Abrir en Music-App</a>
            </body></html>
        """.trimIndent()
        val link = InviteLinks.extractFromInviteHtml(html)
        assertNotNull(link)
        assertEquals("100.64.1.2", link!!.host)
        assertEquals(8787, link.port)
        assertEquals("cod-1", link.code)
    }
}
