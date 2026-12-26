package dev.catalyst.board

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import okhttp3.Dns
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.net.InetAddress
import java.net.Proxy
import java.net.UnknownHostException
import java.security.MessageDigest
import java.util.concurrent.TimeUnit

private val webAddress = Regex(
    """(?i)(?:\bhttps?://|(?<![\w./@-])(?=(?:(?:www|m|music)\.)?(?:youtube\.com|youtu\.be)/))[^\s<>"']+""",
)
private val domain = Regex("""(?:[a-z0-9-]+\.)+[a-z][a-z0-9-]*""")
private val localSuffixes = setOf("localhost", "local", "lan", "internal", "home", "arpa", "onion")

internal fun Idea.webLink(): String? {
    for (text in listOf(title, body)) {
        if (!text.contains("://") && !text.contains("youtu", ignoreCase = true)) continue
        for (match in webAddress.findAll(text)) {
            if (match.value.length > 4096 || '\\' in match.value) continue
            var raw = match.value.trimEnd('.', ',', '!', '?', ';', ':', ']', '}', '”', '’')
            if (raw.endsWith(')') && raw.count { it == ')' } > raw.count { it == '(' }) raw = raw.dropLast(1)
            if (!raw.startsWith("http", true)) raw = "https://$raw"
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

internal data class LinkMetadata(val title: String, val description: String, val image: String? = null)

internal fun readMetadata(html: String): LinkMetadata? {
    var title = ""
    var description = ""
    var image: String? = null
    for (tag in metaTag.findAll(html)) {
        val fields = attribute.findAll(tag.value).associate {
            it.groupValues[1].lowercase() to it.groupValues[2].removeSurrounding("\"").removeSurrounding("'")
        }
        val value = fields["content"] ?: continue
        when ((fields["property"] ?: fields["name"])?.lowercase()) {
            "og:title", "twitter:title" -> if (title.isBlank()) title = value
            "og:image", "og:image:secure_url", "twitter:image", "twitter:image:src" ->
                if (image == null && value.length in 1..4096) image = value.replace("&amp;", "&")
            "description", "og:description", "twitter:description" -> if (description.isBlank()) description = value
        }
        if (title.isNotBlank() && description.isNotBlank() && image != null) break
    }
    if (title.isBlank()) title = pageTitle.find(html)?.groupValues?.get(1).orEmpty()
    if (title.isBlank() && description.isBlank() && image == null) return null
    fun plain(value: String) = value.take(400).replace(Regex("""\s+"""), " ").trim()
        .replace("&quot;", "\"").replace("&#39;", "'").replace("&#x27;", "'")
        .replace("&lt;", "<").replace("&gt;", ">").replace("&nbsp;", " ").replace("&amp;", "&")
    return LinkMetadata(plain(title), plain(description), image)
}


private val videoId = Regex("""[a-zA-Z0-9_-]{11}""")
private val privateKeys = setOf("token", "access_token", "password", "key", "api_key", "auth", "secret", "code", "signature", "x-amz-signature")

internal fun HttpUrl.youtubeVideoId(): String? {
    val path = pathSegments
    val id = when (host) {
        "youtu.be", "www.youtu.be" -> path.firstOrNull()
        "youtube.com", "www.youtube.com", "m.youtube.com", "music.youtube.com", "www.youtube-nocookie.com" ->
            when (path.firstOrNull()) {
                "watch" -> queryParameter("v")
                "live", "shorts", "embed", "v" -> path.getOrNull(1)
                else -> null
            }
        else -> null
    }
    return id?.takeIf(videoId::matches)
}

internal fun HttpUrl.canPreview(): Boolean =
    isHttps && port == 443 && username.isEmpty() && password.isEmpty() &&
        host.length <= 253 && domain.matches(host) && host.substringAfterLast('.') !in localSuffixes &&
        queryParameterNames.none { it.lowercase() in privateKeys } && toString().length <= 4096

// Redirects, HTML image tags and oEmbed all go through the same URL policy and DNS guard.
private fun fetch(start: HttpUrl, accept: String, limit: Long): Pair<HttpUrl, ByteArray>? {
    var url = start
    repeat(4) {
        if (!url.canPreview()) return null
        val request = Request.Builder().url(url).header("Accept", accept).build()
        previewClient.newCall(request).execute().use { response ->
            if (response.isRedirect) {
                val location = response.header("Location") ?: return null
                url = url.resolve(location) ?: return null
            } else {
                val type = response.body?.contentType() ?: return null
                if (!response.isSuccessful) return null
                if (accept == "image/*") {
                    if (type.type != "image" || type.subtype !in setOf("jpeg", "png", "webp")) return null
                } else if (type.type + "/" + type.subtype != accept) return null
                return url to response.peekBody(limit).bytes()
            }
        }
    }
    return null
}

internal typealias PreviewFetch = (HttpUrl, String, Long) -> Pair<HttpUrl, ByteArray>?

private fun metadata(link: HttpUrl, download: PreviewFetch): LinkMetadata? {
    val id = link.youtubeVideoId()
    if (id != null) {
        // Only send the canonical public video identifier, never a share token or playlist.
        val watch = "https://www.youtube.com/watch?v=$id".toHttpUrl()
        val endpoint = "https://www.youtube.com/oembed".toHttpUrl().newBuilder()
            .addQueryParameter("url", watch.toString()).addQueryParameter("format", "json").build()
        val video = runCatching {
            val json = download(endpoint, "application/json", 32 * 1024L)?.second ?: return@runCatching null
            JSONObject(json.decodeToString())
        }.getOrNull()
        val title = video?.optString("title").orEmpty().trim().take(400)
        val thumbnail = "https://i.ytimg.com/vi/$id/hqdefault.jpg"
        if (title.isNotEmpty()) return LinkMetadata(title, video?.optString("author_name").orEmpty().take(400), thumbnail)
        val fallback = runCatching { htmlMetadata(watch, download) }.getOrNull()
        return LinkMetadata(fallback?.title.orEmpty(), fallback?.description.orEmpty(), thumbnail)
    }
    return htmlMetadata(link, download)
}

private fun htmlMetadata(url: HttpUrl, download: PreviewFetch): LinkMetadata? {
    val (finalUrl, data) = download(url, "text/html", 192 * 1024L) ?: return null
    val meta = readMetadata(data.decodeToString()) ?: return null
    return meta.copy(image = meta.image?.let { finalUrl.resolve(it)?.toString() })
}

private const val MAX_IMAGE = 1_500_000

private fun decodeImage(bytes: ByteArray): Bitmap? {
    if (bytes.isEmpty() || bytes.size > MAX_IMAGE) return null
    val options = BitmapFactory.Options().apply { inJustDecodeBounds = true; inSampleSize = 1 }
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)
    if (options.outWidth !in 1..8192 || options.outHeight !in 1..8192) return null
    options.inJustDecodeBounds = false
    while (maxOf(options.outWidth, options.outHeight) / options.inSampleSize > 640) options.inSampleSize *= 2
    return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)
}

internal data class Preview(val title: String, val description: String, val image: Bitmap?, val complete: Boolean = true)

internal class PreviewFile(cache: File, private val link: HttpUrl) {
    private val directory = File(cache, "link-previews")
    private val file = File(directory, MessageDigest.getInstance("SHA-256").digest(link.toString().toByteArray())
        .joinToString("") { "%02x".format(it) })

    fun read(): Preview? = runCatching {
        if (file.length() !in 4L..(MAX_IMAGE + 4096L) ||
            System.currentTimeMillis() - file.lastModified() > TimeUnit.DAYS.toMillis(7)) return null
        DataInputStream(file.inputStream().buffered()).use {
            Preview(it.readUTF(), it.readUTF(), decodeImage(it.readBytes()))
        }
    }.getOrNull()

    fun load(download: PreviewFetch = ::fetch): Preview? {
        if (!link.canPreview()) return null
        val meta = runCatching { metadata(link, download) }.getOrNull() ?: return null
        val bytes = runCatching {
            meta.image?.toHttpUrlOrNull()?.takeIf { it.canPreview() }
                ?.let { download(it, "image/*", MAX_IMAGE + 1L)?.second }
        }.getOrNull()
        val image = bytes?.let { runCatching { decodeImage(it) }.getOrNull() }
        // Do not make a transient preview failure sticky.
        if (meta.title.isBlank() && meta.description.isBlank() && image == null) return null
        val complete = meta.title.isNotBlank() && (meta.image == null || image != null)
        if (complete) runCatching {
            directory.mkdirs()
            val tmp = File.createTempFile("preview", ".tmp", directory)
            try {
                DataOutputStream(tmp.outputStream().buffered()).use {
                    it.writeUTF(meta.title)
                    it.writeUTF(meta.description)
                    if (bytes != null) it.write(bytes)
                }
                tmp.renameTo(file)
                var total = 0L
                directory.listFiles()?.sortedByDescending { it.lastModified() }?.forEachIndexed { index, entry ->
                    total += entry.length()
                    if (index >= 100 || total > 20 * 1024 * 1024) entry.delete()
                }
            } finally {
                tmp.delete()
            }
        }
        return Preview(meta.title, meta.description, image, complete)
    }
}
