package dev.catalyst.board

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.Dns
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.net.InetAddress
import java.net.Proxy
import java.net.UnknownHostException
import java.util.concurrent.TimeUnit

private val webAddress = Regex("""(?i)\bhttps?://[^\s<>"']+""")
private val domain = Regex("""(?:[a-z0-9-]+\.)+[a-z][a-z0-9-]*""")
private val localSuffixes = setOf("localhost", "local", "lan", "internal", "home", "arpa", "onion")

internal fun Idea.webLink(): String? {
    for (text in listOf(title, body)) {
        if (!text.contains("://")) continue
        for (match in webAddress.findAll(text)) {
            if (match.value.length > 4096 || '\\' in match.value) continue
            var raw = match.value.trimEnd('.', ',', '!', '?', ';', ':', ']', '}', '”', '’')
            if (raw.endsWith(')') && raw.count { it == ')' } > raw.count { it == '(' }) raw = raw.dropLast(1)
            val url = raw.toHttpUrlOrNull() ?: continue
            if (url.username.isNotEmpty() || url.password.isNotEmpty()) continue
            if (url.host.length > 253 || !domain.matches(url.host)) continue
            if (url.host.substringAfterLast('.') in localSuffixes) continue
            return url.toString()
        }
    }
    return null
}

internal fun InetAddress.isPublicAddress(): Boolean {
    if (isAnyLocalAddress || isLinkLocalAddress || isLoopbackAddress || isSiteLocalAddress || isMulticastAddress) return false
    val (a, b, c, d) = address.map { it.toInt() and 255 }
    if (address.size == 16) {
        // Global unicast only, excluding special-purpose, documentation and 6to4 ranges.
        return when ((a shl 8) or b) {
            0x2001 -> c >= 2 && !(c == 0x0d && d == 0xb8)
            0x2002, 0x3fff -> false
            else -> a in 0x20..0x3f
        }
    }
    return a in 1..223 && !(a == 100 && b in 64..127) &&
        !(a == 192 && (b == 0 || b == 88 && c == 99)) &&
        !(a == 198 && (b in 18..19 || b == 51 && c == 100)) &&
        !(a == 203 && b == 0 && c == 113)
}

private val previewClient by lazy {
    OkHttpClient.Builder()
        .callTimeout(8, TimeUnit.SECONDS)
        .followRedirects(false)
        .proxy(Proxy.NO_PROXY)
        // Validate the exact addresses the socket can connect to, not a separate DNS lookup.
        .dns(object : Dns {
            override fun lookup(hostname: String): List<InetAddress> =
                Dns.SYSTEM.lookup(hostname).filter { it.isPublicAddress() }
                    .ifEmpty { throw UnknownHostException() }
        })
        .build()
}

private val pageTitle = Regex("""(?i)<title\b[^<>]*>([^<]*)</title\s*>""")
private val metaTag = Regex("""(?i)<meta\s[^<>]*>""")
private val attribute = Regex("""(?i)\s(property|name|content)\s*=\s*("[^"]*"|'[^']*'|[^\s"']+)""")

internal data class LinkMetadata(val title: String, val description: String)

internal fun readMetadata(html: String): LinkMetadata? {
    var title = ""
    var description = ""
    for (tag in metaTag.findAll(html)) {
        val fields = attribute.findAll(tag.value).associate {
            it.groupValues[1].lowercase() to it.groupValues[2].removeSurrounding("\"").removeSurrounding("'")
        }
        val value = fields["content"] ?: continue
        when ((fields["property"] ?: fields["name"])?.lowercase()) {
            "og:title", "twitter:title" -> if (title.isBlank()) title = value
            "description", "og:description", "twitter:description" -> if (description.isBlank()) description = value
        }
        if (title.isNotBlank() && description.isNotBlank()) break
    }
    if (title.isBlank()) title = pageTitle.find(html)?.groupValues?.get(1).orEmpty()
    if (title.isBlank() && description.isBlank()) return null
    fun plain(value: String) = value.take(400).replace(Regex("""\s+"""), " ").trim()
        .replace("&quot;", "\"").replace("&#39;", "'").replace("&#x27;", "'")
        .replace("&lt;", "<").replace("&gt;", ">").replace("&nbsp;", " ").replace("&amp;", "&")
    return LinkMetadata(plain(title), plain(description))
}

private fun fetchMetadata(url: String): LinkMetadata? {
    val request = Request.Builder().url(url).header("Accept", "text/html").build()
    return try {
        previewClient.newCall(request).execute().use { response ->
            if (!response.isSuccessful || response.body?.contentType()?.subtype != "html") return null
            readMetadata(response.peekBody(64 * 1024L).string())
        }
    } catch (_: IOException) {
        null
    } catch (_: SecurityException) {
        null
    }
}

@Composable
internal fun LinkPreview(url: String) = key(url) {
    val link = remember { url.toHttpUrl() }
    val browser = LocalUriHandler.current
    val scope = rememberCoroutineScope()
    var metadata by remember { mutableStateOf<LinkMetadata?>(null) }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    Column(
        Modifier.fillMaxWidth().testTag("linkPreview")
            .background(cream.copy(.08f), RoundedCornerShape(16.dp)).padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text(link.host, color = cream, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
        val title = metadata?.title?.takeIf { it.isNotBlank() }
            ?: link.pathSegments.lastOrNull { it.isNotBlank() }?.replace('-', ' ')?.replace('_', ' ')
        if (title != null) Text(title, color = cream, maxLines = 2, overflow = TextOverflow.Ellipsis)
        val detail = error ?: metadata?.description
        if (!detail.isNullOrBlank()) {
            Text(detail, color = cream.copy(.78f), fontSize = 14.sp, maxLines = 3, overflow = TextOverflow.Ellipsis)
        }
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (link.isHttps && link.port == 443 && metadata == null) {
                LabelButton(if (loading) "Loading…" else "Load preview", "loadPreview", {
                    loading = true
                    error = null
                    scope.launch {
                        metadata = withContext(Dispatchers.IO) { fetchMetadata(url) }
                        if (metadata == null) error = "Preview unavailable. You can still open the link."
                        loading = false
                    }
                }, enabled = !loading, color = cream.copy(.12f), foreground = cream)
            }
            LabelButton("Open link", "openLink", {
                try {
                    browser.openUri(url)
                } catch (_: IllegalArgumentException) {
                    error = "No browser available."
                } catch (_: SecurityException) {
                    error = "Couldn't open this link."
                }
            }, color = cream)
        }
    }
}
