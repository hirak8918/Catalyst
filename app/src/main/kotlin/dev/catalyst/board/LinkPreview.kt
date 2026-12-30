package dev.catalyst.board

import android.content.Context
import android.util.LruCache
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl

// A board card and its open editor share the result, including a fetch that finishes after Done.
private class PreviewState {
    var preview by mutableStateOf<Preview?>(null)
    var loading by mutableStateOf(false)
    private var tried = false

    fun request(context: Context, scope: CoroutineScope, link: HttpUrl, retry: Boolean) {
        if (!link.canPreview() || loading || preview?.complete == true || (tried && !retry)) return
        loading = true
        tried = true
        scope.launch {
            try {
                val result = withContext(Dispatchers.IO) {
                    val cache = PreviewFile(context.cacheDir, link)
                    cache.read() ?: cache.load()
                }
                if (result != null) preview = result
            } finally {
                loading = false
            }
        }
    }
}

private val recent = object : LruCache<HttpUrl, PreviewState>(8) {
    override fun create(key: HttpUrl) = PreviewState()
}

// A fast paste followed by Done can dismiss the editor before its debounce finishes.
@Composable
internal fun closeWithPreview(idea: Idea, onClose: () -> Unit): () -> Unit {
    val context = LocalContext.current.applicationContext
    val scope = LocalLifecycleOwner.current.lifecycleScope
    return {
        idea.webLink()?.toHttpUrl()?.let { link ->
            recent.get(link)?.request(context, scope, link, retry = false)
        }
        onClose()
    }
}

@Composable
private fun rememberPreview(link: HttpUrl, online: Boolean): PreviewState {
    val state = remember(link) { checkNotNull(recent.get(link)) }
    val context = LocalContext.current.applicationContext
    val scope = LocalLifecycleOwner.current.lifecycleScope
    LaunchedEffect(link, online) {
        if (!link.canPreview() || state.preview?.complete == true || state.loading) return@LaunchedEffect
        if (online) {
            // Wait while typing a partial link. A complete video ID is already unambiguous.
            if (link.youtubeVideoId() == null) delay(550)
            state.request(context, scope, link, retry = true)
        } else if (state.preview == null) {
            val cached = withContext(Dispatchers.IO) { PreviewFile(context.cacheDir, link).read() }
            if (cached != null) state.preview = cached
        }
    }
    return state
}

@Composable
internal fun LinkCard(url: String, title: String, modifier: Modifier = Modifier, foreground: Color = ink) {
    val link = remember(url) { url.toHttpUrl() }
    val preview = rememberPreview(link, online = false).preview
    val image = preview?.image
    val label = title.linkCaption().ifBlank { preview?.title.orEmpty() }.ifBlank {
        if (link.youtubeVideoId() != null) "YouTube video" else link.pageName().orEmpty()
    }
    val host = link.host.removePrefix("www.")
    val hostOnly = label.isBlank() && image == null
    Column(modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            Symbol(Mark.Connect, foreground, 16.dp)
            Text(host, color = if (hostOnly) foreground else foreground.copy(.8f),
                fontWeight = FontWeight.Medium, fontSize = if (hostOnly) 16.sp else 12.sp,
                lineHeight = if (hostOnly) 20.sp else 15.sp, maxLines = if (hostOnly) 3 else 1,
                overflow = TextOverflow.Ellipsis)
        }
        if (image != null) {
            Image(image.asImageBitmap(), null, Modifier.fillMaxWidth().weight(1f).clip(RoundedCornerShape(8.dp)),
                contentScale = ContentScale.Crop)
        }
        if (label.isNotBlank()) Text(label, color = foreground, fontSize = 16.sp, lineHeight = 19.sp,
            fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
        if (image == null && !preview?.description.isNullOrBlank()) {
            Text(preview.description.orEmpty(), color = foreground.copy(.8f),
                fontSize = 14.sp, lineHeight = 18.sp, maxLines = 3, overflow = TextOverflow.Ellipsis)
        }
    }
}

// The canvas should identify the page without exposing a pasted query string.
private val pastedAddress = Regex("""(?i)(?:https?://|(?:www\.|m\.|music\.)?(?:youtube\.com|youtu\.be)/)\S+""")
internal fun String.linkCaption() = replace(pastedAddress, "").trim()

private fun HttpUrl.pageName() = pathSegments.lastOrNull { it.isNotBlank() }
    ?.replace('-', ' ')?.replace('_', ' ')

@Composable
internal fun LinkPreview(url: String) = key(url) {
    val link = remember { url.toHttpUrl() }
    val browser = LocalUriHandler.current
    val state = rememberPreview(link, online = true)
    val preview = state.preview
    var error by remember { mutableStateOf<String?>(null) }
    Column(
        Modifier.fillMaxWidth().testTag("linkPreview")
            .background(cream.copy(.08f), RoundedCornerShape(16.dp)).padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(link.host, color = cream.copy(.8f), fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        preview?.image?.let { image ->
            Image(image.asImageBitmap(), null, Modifier.fillMaxWidth().aspectRatio(16f / 9f)
                .clip(RoundedCornerShape(10.dp)).testTag("linkThumbnail"), contentScale = ContentScale.Crop)
        }
        val title = preview?.title?.takeIf { it.isNotBlank() }
            ?: link.pageName()
        if (title != null) Text(title, color = cream, fontWeight = FontWeight.SemiBold,
            fontSize = 17.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
        val detail = error ?: if (state.loading) "Loading…" else preview?.description
        if (!detail.isNullOrBlank()) {
            Text(detail, color = cream.copy(.78f), fontSize = 14.sp, maxLines = 3, overflow = TextOverflow.Ellipsis)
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
