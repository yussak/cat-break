package app.catpause

import android.content.Context
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.InterruptedIOException
import java.io.OutputStream
import java.net.URI
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.security.MessageDigest
import javax.net.ssl.HttpsURLConnection
import org.json.JSONObject

internal data class AppRelease(
    val versionCode: Long,
    val title: String,
    val apkUrl: URI,
    val size: Long,
    val sha256: String
)

internal interface AppUpdateSource {
    fun latest(): AppRelease?
    fun download(release: AppRelease): File
}

internal class GitHubUpdates(private val context: Context) : AppUpdateSource {
    private val directory = File(context.cacheDir, "app-updates")

    override fun latest(): AppRelease? {
        val installed = installedPackage()
        directory.listFiles()?.forEach { file ->
            val code = file.name.removePrefix("cat-break-").removeSuffix(".apk").toLongOrNull()
            if (code != null && code <= installed.longVersionCode) file.delete()
        }
        val body = fetch(API_URL, "application/vnd.github+json") { input ->
            ByteArrayOutputStream().apply { input.copyBounded(this, MAX_METADATA_BYTES) }
                .toString(Charsets.UTF_8.name())
        }
        return parseRelease(JSONObject(body), installed.longVersionCode)
    }

    override fun download(release: AppRelease): File {
        if (!directory.mkdirs() && !directory.isDirectory) {
            throw IOException("Could not create the update directory")
        }
        val destination = File(directory, "cat-break-${release.versionCode}.apk")
        if (destination.isFile && runCatching { verify(destination, release) }.isSuccess) {
            return destination
        }
        val temporary = File.createTempFile("update-", ".part", directory)
        try {
            fetch(release.apkUrl, "application/octet-stream") { input ->
                temporary.outputStream().use { input.copyBounded(it, release.size) }
            }
            verify(temporary, release)
            Files.move(
                temporary.toPath(),
                destination.toPath(),
                StandardCopyOption.ATOMIC_MOVE,
                StandardCopyOption.REPLACE_EXISTING
            )
            return destination
        } finally {
            temporary.delete()
        }
    }

    private fun verify(file: File, release: AppRelease) {
        if (file.length() != release.size || file.sha256() != release.sha256) {
            throw IOException("The APK differs from the GitHub release asset")
        }
        val packageManager = context.packageManager
        val candidate = packageManager.getPackageArchiveInfo(
            file.absolutePath,
            PackageManager.GET_SIGNING_CERTIFICATES
        )
        if (!isExpectedUpgrade(installedPackage(), candidate, release.versionCode)) {
            throw IOException("The APK does not match the installed app or requested version")
        }
    }

    private fun installedPackage(): PackageInfo = context.packageManager.getPackageInfo(
        context.packageName,
        PackageManager.GET_SIGNING_CERTIFICATES
    )

    private fun <T> fetch(initialUrl: URI, accept: String, read: (InputStream) -> T): T {
        var url = initialUrl
        repeat(6) {
            if (url.scheme != "https" || url.host !in GITHUB_HOSTS ||
                url.userInfo != null || (url.port != -1 && url.port != 443)
            ) {
                throw IOException("Unexpected GitHub connection URL")
            }
            val connection = url.toURL().openConnection() as HttpsURLConnection
            connection.instanceFollowRedirects = false
            connection.connectTimeout = 10_000
            connection.readTimeout = 15_000
            connection.setRequestProperty("User-Agent", "cat-break-android")
            connection.setRequestProperty("Accept", accept)
            try {
                val status = connection.responseCode
                if (status == 200) return connection.inputStream.use(read)
                if (status !in REDIRECT_CODES) throw IOException("GitHub returned HTTP $status")
                val location = connection.getHeaderField("Location")
                    ?: throw IOException("Missing GitHub redirect location")
                url = url.resolve(location)
            } finally {
                connection.disconnect()
            }
        }
        throw IOException("Too many GitHub redirects")
    }

    internal companion object {
        private const val REPOSITORY = "yussak/cat-break"
        private const val APK_NAME = "cat-break.apk"
        private const val MAX_METADATA_BYTES = 512 * 1024L
        private const val MAX_APK_BYTES = 64 * 1024 * 1024L
        private val API_URL = URI("https://api.github.com/repos/$REPOSITORY/releases/latest")
        private val VERSION_TAG = Regex("apk-([1-9][0-9]{0,9})")
        private val DIGEST = Regex("sha256:([a-fA-F0-9]{64})")
        private val GITHUB_HOSTS = setOf(
            "api.github.com", "github.com", "release-assets.githubusercontent.com",
            "objects.githubusercontent.com"
        )
        private val REDIRECT_CODES = setOf(301, 302, 303, 307, 308)

        fun parseRelease(json: JSONObject, installedVersion: Long): AppRelease? {
            val tag = json.optString("tag_name")
            val code = VERSION_TAG.matchEntire(tag)?.groupValues?.get(1)?.toLong()
                ?: throw IOException("Invalid GitHub release tag")
            if (code !in 1..2_100_000_000L) throw IOException("Invalid APK version code")
            if (code <= installedVersion) return null

            val assets = json.optJSONArray("assets") ?: throw IOException("Missing release assets")
            val asset = (0 until assets.length()).asSequence()
                .mapNotNull(assets::optJSONObject)
                .firstOrNull { it.optString("name") == APK_NAME }
                ?: throw IOException("Missing release APK")
            val url = "https://github.com/$REPOSITORY/releases/download/$tag/$APK_NAME"
            if (asset.optString("browser_download_url") != url) {
                throw IOException("Invalid release APK URL")
            }
            val size = asset.optLong("size")
            if (size !in 1..MAX_APK_BYTES) throw IOException("Invalid release APK size")
            val checksum = DIGEST.matchEntire(asset.optString("digest"))?.groupValues?.get(1)
                ?: throw IOException("Missing release APK SHA-256")
            val title = json.optString("name").ifBlank { tag }.take(80)
            return AppRelease(code, title, URI(url), size, checksum.lowercase())
        }

        fun isExpectedUpgrade(installed: PackageInfo, candidate: PackageInfo?, version: Long): Boolean {
            if (candidate == null || candidate.packageName != installed.packageName ||
                candidate.longVersionCode != version || version <= installed.longVersionCode
            ) return false

            val currentSigners = installed.signingInfo?.apkContentsSigners.orEmpty().toSet()
            val candidateSigners = candidate.signingInfo?.apkContentsSigners.orEmpty().toSet()
            return currentSigners.isNotEmpty() && candidateSigners == currentSigners
        }

        private fun InputStream.copyBounded(output: OutputStream, limit: Long) {
            val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
            var total = 0L
            while (true) {
                if (Thread.currentThread().isInterrupted) throw InterruptedIOException()
                val count = read(buffer)
                if (count < 0) return
                total += count
                if (total > limit) throw IOException("GitHub response exceeds the expected size")
                output.write(buffer, 0, count)
            }
        }

        private fun File.sha256(): String {
            val digest = MessageDigest.getInstance("SHA-256")
            inputStream().use { input ->
                val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
                while (true) {
                    val count = input.read(buffer)
                    if (count < 0) break
                    digest.update(buffer, 0, count)
                }
            }
            return digest.digest().joinToString("") { "%02x".format(it) }
        }
    }
}
