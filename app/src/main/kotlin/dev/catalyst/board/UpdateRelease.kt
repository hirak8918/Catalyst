package dev.catalyst.board

import android.content.Context
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.pm.PackageInfoCompat
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.security.MessageDigest
import java.util.concurrent.TimeUnit

private const val repository = "hirak8918/Catalyst"
internal const val repositoryUrl = "https://github.com/$repository"
private const val latestUrl = "https://api.github.com/repos/$repository/releases/latest"
private const val maxMetadata = 256 * 1024L
private const val maxApk = 100 * 1024 * 1024L
private val stable = Regex("""(0|[1-9]\d{0,7})\.(0|[1-9]\d{0,7})\.(0|[1-9]\d{0,7})""")
private val updateClient by lazy {
    OkHttpClient.Builder().followSslRedirects(false).callTimeout(3, TimeUnit.MINUTES).build()
}

internal data class UpdateRelease(
    val version: String,
    val notes: String,
    val size: Long,
    val digest: String,
    val url: String,
)

internal fun isNewerRelease(version: String, installed: String): Boolean {
    val target = stable.matchEntire(version)?.groupValues ?: return false
    val current = stable.matchEntire(installed)?.groupValues ?: return false
    for (i in 1..3) {
        val diff = target[i].toInt() - current[i].toInt()
        if (diff != 0) return diff > 0
    }
    return false
}

internal fun parseRelease(json: JSONObject, installed: String, debug: Boolean): UpdateRelease? {
    if (json.getBoolean("draft") || json.getBoolean("prerelease")) return null
    val tag = json.getString("tag_name")
    val version = tag.removePrefix("v")
    if (!tag.startsWith("v") || !isNewerRelease(version, installed)) return null
    val name = if (debug) "Catalyst-debug.apk" else "Catalyst.apk"
    val assets = json.getJSONArray("assets")
    val apk = (0 until assets.length()).map { assets.getJSONObject(it) }
        .single { it.getString("name") == name && it.getString("state") == "uploaded" }
    val bytes = apk.getLong("size")
    val digest = apk.getString("digest")
    require(bytes in 1L..maxApk && digest.matches(Regex("sha256:[0-9a-f]{64}")))
    // Build the fixed project URL locally. Release notes never supply executable links.
    val url = "$repositoryUrl/releases/download/$tag/$name"
    require(apk.getString("browser_download_url") == url)
    val notes = json.optString("body").take(2048).substringBefore("## Install")
        .replace(Regex("""\[(.*?)\]\([^)]+\)"""), "$1")
        .replace("**", "").replace("## ", "").trim()
    return UpdateRelease(version, notes, bytes, digest.removePrefix("sha256:"), url)
}

@Suppress("DEPRECATION")
internal fun installedPackage(context: Context): PackageInfo =
    context.packageManager.getPackageInfo(context.packageName, signingFlags())

internal fun latestRelease(context: Context): UpdateRelease? {
    val request = Request.Builder().url(latestUrl)
        .header("Accept", "application/vnd.github+json")
        .header("User-Agent", "Catalyst-Android")
        .build()
    val call = updateClient.newCall(request)
    call.timeout().timeout(12, TimeUnit.SECONDS)
    return call.execute().use { response ->
        check(response.isSuccessful)
        val payload = response.peekBody(maxMetadata + 1)
        check(payload.contentLength() <= maxMetadata)
        parseRelease(JSONObject(payload.string()), checkNotNull(installedPackage(context).versionName),
            context.packageName.endsWith(".debug"))
    }
}

// The GitHub digest checks the transfer. Only the installed app's signer is trusted for updates.
internal suspend fun copyVerified(
    input: InputStream, output: OutputStream?, release: UpdateRelease, progress: suspend (Int) -> Unit,
) {
    val hash = MessageDigest.getInstance("SHA-256")
    val buffer = ByteArray(32 * 1024)
    var received = 0L
    var last = 0
    while (true) {
        currentCoroutineContext().ensureActive()
        val length = input.read(buffer)
        if (length == -1) break
        received += length
        check(received <= release.size)
        hash.update(buffer, 0, length)
        output?.write(buffer, 0, length)
        val percent = (100 * received / release.size).toInt()
        if (percent > last) {
            last = percent
            progress(percent)
        }
    }
    check(received == release.size)
    val expected = release.digest.chunked(2).map { it.toInt(16).toByte() }.toByteArray()
    check(MessageDigest.isEqual(hash.digest(), expected))
}

@Suppress("DEPRECATION")
private fun signingFlags() = if (Build.VERSION.SDK_INT >= 28) PackageManager.GET_SIGNING_CERTIFICATES
    else PackageManager.GET_SIGNATURES

@Suppress("DEPRECATION")
internal fun validUpgrade(installed: PackageInfo, candidate: PackageInfo, version: String): Boolean {
    fun PackageInfo.signers() = if (Build.VERSION.SDK_INT >= 28) signingInfo?.apkContentsSigners?.toSet()
        else signatures?.toSet()
    val trusted = installed.signers()
    return candidate.packageName == installed.packageName && candidate.versionName == version &&
        isNewerRelease(version, installed.versionName.orEmpty()) &&
        PackageInfoCompat.getLongVersionCode(candidate) > PackageInfoCompat.getLongVersionCode(installed) &&
        !trusted.isNullOrEmpty() && candidate.signers() == trusted
}

// Keep incomplete downloads separate. Recheck the bytes and installed signer before every reuse.
internal suspend fun verifiedUpdate(
    directory: File, release: UpdateRelease, progress: suspend (Int) -> Unit,
    validate: (File) -> Boolean, fetch: () -> InputStream,
): File {
    require(release.digest.matches(Regex("[0-9a-f]{64}")))
    val cached = File(directory, "Catalyst-${release.digest}.apk")
    if (cached.isFile && cached.length() == release.size) {
        val intact = try {
            cached.inputStream().use { copyVerified(it, null, release) {} }
            true
        } catch (e: CancellationException) {
            throw e
        } catch (_: IllegalStateException) {
            false
        } catch (_: IOException) {
            false
        }
        if (intact) {
            progress(100)
            check(validate(cached))
            currentCoroutineContext().ensureActive()
            return cached
        }
    }
    val file = File.createTempFile("Catalyst-part-", ".apk", directory)
    try {
        fetch().use { input ->
            file.outputStream().use { output -> copyVerified(input, output, release, progress) }
        }
        check(validate(file))
        currentCoroutineContext().ensureActive()
        Files.move(file.toPath(), cached.toPath(), StandardCopyOption.REPLACE_EXISTING)
        return cached
    } finally {
        file.delete()
    }
}

@Suppress("DEPRECATION")
internal suspend fun downloadUpdate(context: Context, release: UpdateRelease, progress: suspend (Int) -> Unit): File {
    val directory = File(context.cacheDir, "updates").apply { mkdirs() }
    return verifiedUpdate(directory, release, progress, validate = { file ->
        val apk = checkNotNull(context.packageManager.getPackageArchiveInfo(file.path, signingFlags()))
        validUpgrade(installedPackage(context), apk, release.version)
    }) {
        val request = Request.Builder().url(release.url).build()
        val response = updateClient.newCall(request).execute()
        if (!response.isSuccessful) {
            response.close()
            error("Download failed (${response.code})")
        }
        // Closing the stream in verifiedUpdate also closes the response body.
        checkNotNull(response.body).byteStream()
    }
}
