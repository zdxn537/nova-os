package app.nova.os.update

import java.io.ByteArrayInputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Update-Logik ohne Netz: Releases auswerten, Versionen vergleichen, Prüfsummen. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29])
class UpdateTest {

    private fun release(tag: String, draft: Boolean = false, prerelease: Boolean = false, host: String = "github.com") = """
        {"tag_name":"$tag","draft":$draft,"prerelease":$prerelease,"assets":[
          {"name":"nova-os-$tag.apk","browser_download_url":"https://$host/zdxn537/nova-os/releases/download/$tag/nova-os-$tag.apk"},
          {"name":"SHA256SUMS.txt","browser_download_url":"https://$host/zdxn537/nova-os/releases/download/$tag/SHA256SUMS.txt"}
        ]}
    """.trimIndent()

    @Test
    fun picksTheFirstPublishedReleaseWithApkAndChecksums() {
        val json = "[" + release("v0.4.0", draft = true) + "," + release("v0.3.1-beta", prerelease = true) + "," + release("v0.3.0") + "]"
        val found = UpdateCatalog.parse(json)!!
        assertEquals("v0.3.0", found.tagName)
        assertEquals("nova-os-v0.3.0.apk", found.apkName)
    }

    @Test
    fun ignoresDownloadsFromOtherHosts() {
        assertNull(UpdateCatalog.parse("[" + release("v0.3.0", host = "evil.example") + "]"))
    }

    @Test
    fun comparesVersionsNumerically() {
        assertTrue(UpdateVersion.isNewer("v0.10.0", "0.9.9"))
        assertTrue(UpdateVersion.isNewer("v0.2.1", "0.2.0"))
        assertFalse(UpdateVersion.isNewer("v0.2.0", "0.2.0"))
        assertFalse(UpdateVersion.isNewer("v0.1.9", "0.2.0"))
    }

    @Test
    fun checksumMustMatchTheNamedFile() {
        val hex = UpdateChecksums.sha256Hex(ByteArrayInputStream("nova".toByteArray()))
        val sums = UpdateChecksums.parse("$hex  nova-os-v0.3.0.apk\n" + "0".repeat(64) + "  other.apk")
        assertTrue(UpdateChecksums.matches(sums, "nova-os-v0.3.0.apk", hex))
        assertFalse(UpdateChecksums.matches(sums, "other.apk", hex))
        assertFalse(UpdateChecksums.matches(sums, "missing.apk", hex))
    }
}
