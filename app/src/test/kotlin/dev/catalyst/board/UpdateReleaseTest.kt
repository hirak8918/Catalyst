package dev.catalyst.board

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayOutputStream

class UpdateReleaseTest {
    @get:Rule val temporary = TemporaryFolder()

    @Test
    fun retriesReuseOnlyFullyVerifiedApks() {
        val release = UpdateRelease("1.2.0", "", 3,
            "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad", "")
        val directory = temporary.newFolder()
        var downloads = 0
        var validations = 0
        var trusted = true
        var payload = "abd"
        fun fetch() = runBlocking {
            verifiedUpdate(directory, release, {}, validate = {
                validations++
                trusted
            }) {
                downloads++
                payload.byteInputStream()
            }
        }
        assertThrows(IllegalStateException::class.java) { fetch() }
        assertTrue(directory.listFiles()!!.isEmpty())
        assertEquals(0, validations)
        payload = "abc"
        val cached = fetch()
        assertEquals(cached, fetch())
        assertEquals(2, downloads)
        assertEquals(2, validations)
        trusted = false
        assertThrows(IllegalStateException::class.java) { fetch() }
        assertEquals(3, validations)
        trusted = true
        cached.writeText("bad")
        assertEquals("abc", fetch().readText())
        assertEquals(3, downloads)
        assertEquals(1, directory.listFiles()!!.size)
    }

    @Test
    fun acceptsOnlyNewerStableVersions() {
        for (version in listOf("1.1.3", "1.1.10", "1.10.0", "2.0.0")) {
            assertTrue(version, isNewerRelease(version, "1.1.2"))
        }
        for (version in listOf("1.1.2", "1.1.1", "0.9.99", "1.2", "1.2.0-beta", "2.0.0/extra", "99999999999.1.0")) {
            assertFalse(version, isNewerRelease(version, "1.1.2"))
        }
    }

    @Test
    fun verifiesBytesAndSizeBeforeInstallation() {
        val release = UpdateRelease("1.2.0", "", 3,
            "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad", "")
        val output = ByteArrayOutputStream()
        val progress = mutableListOf<Int>()
        runBlocking {
            copyVerified("abc".byteInputStream(), output, release) { progress.add(it) }
        }
        assertEquals("abc", output.toString("UTF-8"))
        assertEquals(listOf(100), progress)
        for (data in listOf("ab", "abcd", "abd")) {
            assertThrows(IllegalStateException::class.java) {
                runBlocking { copyVerified(data.byteInputStream(), ByteArrayOutputStream(), release) {} }
            }
        }
    }
}
