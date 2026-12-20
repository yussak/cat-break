package app.catpause.application

import java.io.File
import java.net.URI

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
