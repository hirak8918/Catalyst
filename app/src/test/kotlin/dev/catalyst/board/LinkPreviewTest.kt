package dev.catalyst.board

import java.net.InetAddress
import okhttp3.HttpUrl.Companion.toHttpUrl
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LinkPreviewTest {
    private val idea = Idea(1, "", "", 0, 0f, 0f, 0f, 1, 1)

    @Test
    fun identifiesCanonicalAndSharedYouTubeLinks() {
        val id = "M7lc1UVf-VE"
        for (url in listOf(
            "https://www.youtube.com/watch?list=example&v=$id&t=42",
            "https://youtu.be/$id?si=share",
            "youtube.com/shorts/$id",
            "https://m.youtube.com/live/$id",
            "https://www.youtube-nocookie.com/embed/$id",
            "https://music.youtube.com/watch?v=$id",
        )) {
            val link = requireNotNull(idea.copy(body = "See ($url).").webLink()).toHttpUrl()
            assertTrue(link.canPreview())
            assertEquals(id, link.youtubeVideoId())
        }
        assertNull("https://youtube.com.example.org/watch?v=$id".toHttpUrl().youtubeVideoId())
        assertNull("https://youtu.be/not-valid".toHttpUrl().youtubeVideoId())
        assertNull(idea.copy(title = "ftp://youtu.be/$id").webLink())
    }

    @Test
    fun limitsAutomaticPreviewsAndReadsSocialImages() {
        for (url in listOf("https://example.org:8443", "http://example.org", "https://example.org/?key=private",
            "https://root@example.org", "https://127.0.0.1", "https://test.local")) {
            assertFalse(url, url.toHttpUrl().canPreview())
        }
        val html = """<title>Sketch</title><meta content="/preview?a=1&amp;b=2" property="og:image">"""
        assertEquals(LinkMetadata("Sketch", "", "/preview?a=1&b=2"), readMetadata(html))
    }

    @Test
    fun microphoneMeterClampsPeaksAndPreservesSilence() {
        assertEquals(0f, microphoneLevel(0), 0f)
        assertTrue(microphoneLevel(250) in 0.01f..0.5f)
        assertTrue(microphoneLevel(2400) > microphoneLevel(250))
        assertEquals(1f, microphoneLevel(32768), 0f)
    }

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
