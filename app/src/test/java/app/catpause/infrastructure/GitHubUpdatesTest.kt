package app.catpause.infrastructure

import android.content.pm.PackageInfo
import android.content.pm.Signature
import android.content.pm.SigningInfo
import java.io.IOException
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
@GraphicsMode(GraphicsMode.Mode.LEGACY)
class GitHubUpdatesTest {
    @Test
    fun `finds the newer APK and its GitHub digest`() {
        val update = checkNotNull(GitHubUpdates.parseRelease(release(), 6))
        assertEquals(7L, update.versionCode)
        assertEquals("scene break 0.1.6", update.title)
        assertEquals(URL, update.apkUrl.toString())
        assertEquals(2048L, update.size)
        assertEquals(DIGEST, update.sha256)
    }

    @Test
    fun `selects scene break even when the legacy APK is listed first`() {
        val release = release()
        val current = release.getJSONArray("assets").getJSONObject(0)
        val legacy = JSONObject(current.toString())
            .put("name", "cat-break.apk")
            .put("browser_download_url", URL.replace("scene-break.apk", "cat-break.apk"))
        release.put("assets", JSONArray().put(legacy).put(current))
        assertEquals(URL, checkNotNull(GitHubUpdates.parseRelease(release, 6)).apkUrl.toString())
    }

    @Test
    fun `ignores releases at or below the installed version`() {
        assertNull(GitHubUpdates.parseRelease(release(), 7))
        assertNull(GitHubUpdates.parseRelease(release(), 8))
    }

    @Test(expected = IOException::class)
    fun `rejects an asset from another repository`() {
        GitHubUpdates.parseRelease(release(url = URL.replace("yussak", "other")), 6)
    }

    @Test(expected = IOException::class)
    fun `rejects an asset without a GitHub digest`() {
        GitHubUpdates.parseRelease(release(digest = ""), 6)
    }

    @Test
    fun `requires the same package and signer and the expected newer version`() {
        val installed = packageInfo("app.catpause", 6, 1)
        assertTrue(GitHubUpdates.isExpectedUpgrade(installed, packageInfo("app.catpause", 7, 1), 7))
        assertFalse(GitHubUpdates.isExpectedUpgrade(installed, packageInfo("other.app", 7, 1), 7))
        assertFalse(GitHubUpdates.isExpectedUpgrade(installed, packageInfo("app.catpause", 7, 2), 7))
        assertFalse(GitHubUpdates.isExpectedUpgrade(installed, packageInfo("app.catpause", 8, 1), 7))
        assertFalse(GitHubUpdates.isExpectedUpgrade(installed, packageInfo("app.catpause", 6, 1), 6))
        assertFalse(GitHubUpdates.isExpectedUpgrade(installed, null, 7))
    }

    private fun release(url: String = URL, digest: String = "sha256:$DIGEST"): JSONObject {
        val asset = JSONObject()
            .put("name", "scene-break.apk")
            .put("size", 2048)
            .put("browser_download_url", url)
            .put("digest", digest)
        return JSONObject()
            .put("tag_name", "apk-7")
            .put("name", "scene break 0.1.6")
            .put("assets", JSONArray().put(asset))
    }

    private fun packageInfo(id: String, version: Long, signer: Byte) = PackageInfo().apply {
        packageName = id
        setLongVersionCode(version)
        signingInfo = SigningInfo().also {
            shadowOf(it).setSignatures(arrayOf(Signature(byteArrayOf(signer))))
        }
    }

    private companion object {
        const val URL = "https://github.com/yussak/cat-break/releases/download/apk-7/scene-break.apk"
        val DIGEST = "a".repeat(64)
    }
}
