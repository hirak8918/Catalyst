package dev.catalyst.board

import java.net.InetAddress
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LinkPreviewTest {
    private val idea = Idea(1, "", "", 0, 0f, 0f, 0f, 1, 1)

    @Test
    fun selectsFirstWebUrlFromTitleThenBodyWithoutSurroundingProse() {
        val note = idea.copy(
            title = "See HTTPS://Example.COM/sketch?a=1&b=2#intro.",
            body = "More at (http://example.org/Idea_(project)), then https://example.net",
        )
        assertEquals("https://example.com/sketch?a=1&b=2#intro", note.webLink())
        assertEquals("http://example.org/Idea_(project)", note.copy(title = "").webLink())
        assertEquals("https://example.com/", idea.copy(body = "https:// https://example.com").webLink())
    }

    @Test
    fun skipsLocalAddressesCredentialsAndNonWebSchemes() {
        val body = """
            file:///data/private ftp://example.org intent://example.com
            https://user:pass@example.com https://example.com@other.org
            http://localhost http://service.local https://[::1] https://127.0.0.1
            http://10.0.0.1 https://127.1 https://2130706433
        """.trimIndent()
        assertNull(idea.copy(body = body).webLink())
        assertEquals("https://example.org/", idea.copy(body = "$body https://example.org").webLink())
    }

    @Test
    fun limitsDnsAnswersToPublicAddresses() {
        for (host in listOf(
            "127.0.0.1", "10.0.0.2", "172.31.0.2", "192.168.10.20", "100.64.0.1",
            "169.254.0.1", "224.0.0.1", "255.255.255.255", "0.0.0.0", "::1", "::",
            "fe80::1", "fc00::1", "::ffff:10.0.0.2", "2002::1", "2001:db8::2",
        )) assertFalse(host, InetAddress.getByName(host).isPublicAddress())
        for (host in listOf("8.8.8.8", "2606:4700:4700::1111")) {
            assertTrue(host, InetAddress.getByName(host).isPublicAddress())
        }
    }

    @Test
    fun parsesOpenGraphAndFallsBackToTitleAndDescription() {
        assertEquals(
            LinkMetadata("Film & video", "Three ideas"),
            readMetadata("""
                <title>Generic</title>
                <meta content="Film &amp; video" property='og:title'>
                <meta name="description" content="Three ideas">
            """.trimIndent()),
        )
        assertEquals(LinkMetadata("Another thought", ""), readMetadata("<TITLE>Another\nthought</TITLE>"))
        assertNull(readMetadata("<body>nothing here</body>"))
        assertTrue(readMetadata("<title>" + "x".repeat(5000) + "</title>")!!.title.length <= 400)
    }
}
