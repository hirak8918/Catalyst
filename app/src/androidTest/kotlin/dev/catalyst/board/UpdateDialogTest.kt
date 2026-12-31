package dev.catalyst.board

import android.content.Context
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.os.Build
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class UpdateDialogTest {
    @get:Rule val compose = createComposeRule()

    private fun fixture() = JSONObject("""
        {
            "tag_name": "v1.2.0", "draft": false, "prerelease": false,
            "body": "Move between boards faster.",
            "assets": [{
                "name":"Catalyst.apk", "state":"uploaded", "size":9000000,
                "digest":"sha256:${"a".repeat(64)}",
                "browser_download_url":"https://github.com/hirak8918/Catalyst/releases/download/v1.2.0/Catalyst.apk"
            }]
        }
    """)

    @Test
    fun stableReleasePromptsBeforeAnyDownload() {
        val update = checkNotNull(parseRelease(fixture(), "1.1.2", debug = false))
        var selected: UpdateRelease? = null
        compose.setContent {
            CatalystTheme {
                UpdatePrompt(UpdateStatus.Available(update), { selected = it }, {}, {})
            }
        }
        compose.onNodeWithText("Update available").assertIsDisplayed()
        compose.onNodeWithText("Move between boards faster.").assertIsDisplayed()
        compose.onNodeWithText("Later").assertIsDisplayed()
        assertNull(selected)
        compose.onNodeWithTag("updateNow").performClick()
        assertEquals(update, selected)
    }

    @Test
    fun failedTransfersRetryTheSelectedReleaseDirectly() {
        val release = checkNotNull(parseRelease(fixture(), "1.1.2", debug = false))
        var selected: UpdateRelease? = null
        compose.setContent {
            CatalystTheme {
                UpdatePrompt(UpdateStatus.Failure("Interrupted", release), { selected = it },
                    { error("Unexpected metadata request") }, {})
            }
        }
        compose.onNodeWithText("Try again").performClick()
        assertEquals(release, selected)
    }

    @Test
    fun ignoresDraftAndPreviewBuildsAndRejectsUntrustedUrls() {
        assertNull(parseRelease(fixture().put("draft", true), "1.1.2", false))
        assertNull(parseRelease(fixture().put("prerelease", true), "1.1.2", false))
        assertNull(parseRelease(fixture(), "1.2.0", false))
        val json = fixture()
        json.getJSONArray("assets").getJSONObject(0).put("browser_download_url", "https://example.org/app.apk")
        assertThrows(IllegalArgumentException::class.java) { parseRelease(json, "1.1.2", false) }
    }

    @Test
    @Suppress("DEPRECATION")
    fun archiveMustMatchPackageSignerAndVersion() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val current = installedPackage(context)
        val flags = if (Build.VERSION.SDK_INT >= 28) PackageManager.GET_SIGNING_CERTIFICATES
            else PackageManager.GET_SIGNATURES
        val apk = checkNotNull(context.packageManager.getPackageArchiveInfo(context.applicationInfo.sourceDir, flags))
        val version = checkNotNull(current.versionName)
        val previous = PackageInfo().apply {
            packageName = context.packageName
            versionName = "0.0.1"
            versionCode = 1
        }
        assertFalse(validUpgrade(previous, apk, version))
        if (Build.VERSION.SDK_INT >= 28) previous.signingInfo = current.signingInfo
        else previous.signatures = current.signatures
        assertTrue(validUpgrade(previous, apk, version))
        assertFalse(validUpgrade(current, apk, version))
        assertFalse(validUpgrade(previous, apk, "9.9.9"))
        previous.packageName = "another.app"
        assertFalse(validUpgrade(previous, apk, version))
    }
}
