package app.catpause

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.os.SystemClock
import android.provider.Settings
import android.view.View
import android.widget.Button
import android.widget.TextView
import androidx.core.content.FileProvider
import java.io.File
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

internal class UpdateCard(
    private val activity: Activity,
    private val source: AppUpdateSource,
    private val worker: ExecutorService = Executors.newSingleThreadExecutor()
) {
    private val panel = activity.findViewById<View>(R.id.update_panel)
    private val status = activity.findViewById<TextView>(R.id.update_status)
    private val button = activity.findViewById<Button>(R.id.update_button)
    private var lastCheck: Long? = null
    private var working = false
    private var resumed = false
    private var closed = false
    private var awaitingInstallPermission: File? = null

    fun onResume() {
        resumed = true
        awaitingInstallPermission?.let { apk ->
            awaitingInstallPermission = null
            if (activity.packageManager.canRequestPackageInstalls()) {
                openInstaller(apk)
            } else {
                show(activity.getString(R.string.update_permission_needed), R.string.update_install) {
                    requestInstall(apk)
                }
            }
            return
        }
        val previousCheck = lastCheck
        if (!working && (previousCheck == null || SystemClock.elapsedRealtime() - previousCheck >= CHECK_INTERVAL)) {
            check()
        }
    }

    fun onPause() {
        resumed = false
    }

    fun close() {
        closed = true
        worker.shutdownNow()
    }

    private fun check() {
        lastCheck = SystemClock.elapsedRealtime()
        panel.visibility = View.GONE
        runInBackground(source::latest) { result ->
            result.onSuccess { release ->
                if (release != null) {
                    show(activity.getString(R.string.update_available, release.title), R.string.update_download) {
                        download(release)
                    }
                }
            }.onFailure {
                show(activity.getString(R.string.update_check_failed), R.string.update_check_again, ::check)
            }
        }
    }

    private fun download(release: AppRelease) {
        status.setText(R.string.update_downloading)
        button.visibility = View.GONE
        runInBackground({ source.download(release) }) { result ->
            result.onSuccess { apk ->
                showReady(apk)
                if (resumed) requestInstall(apk)
            }.onFailure {
                show(activity.getString(R.string.update_download_failed), R.string.update_retry) {
                    download(release)
                }
            }
        }
    }

    private fun showReady(apk: File) {
        show(activity.getString(R.string.update_ready), R.string.update_install) {
            requestInstall(apk)
        }
    }

    private fun requestInstall(apk: File) {
        if (activity.packageManager.canRequestPackageInstalls()) {
            openInstaller(apk)
        } else {
            awaitingInstallPermission = apk
            try {
                activity.startActivity(
                    Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${activity.packageName}"))
                )
            } catch (_: ActivityNotFoundException) {
                awaitingInstallPermission = null
                status.setText(R.string.update_permission_needed)
            } catch (_: SecurityException) {
                awaitingInstallPermission = null
                status.setText(R.string.update_permission_needed)
            }
        }
    }

    private fun openInstaller(apk: File) {
        if (!apk.isFile) {
            show(activity.getString(R.string.update_download_failed), R.string.update_check_again, ::check)
            return
        }
        try {
            val uri = FileProvider.getUriForFile(activity, "${activity.packageName}.updates", apk)
            activity.startActivity(
                Intent(Intent.ACTION_VIEW)
                    .setDataAndType(uri, "application/vnd.android.package-archive")
                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            )
        } catch (_: ActivityNotFoundException) {
            status.setText(R.string.update_install_failed)
        } catch (_: SecurityException) {
            status.setText(R.string.update_install_failed)
        }
    }

    private fun show(message: String, actionLabel: Int, action: () -> Unit) {
        panel.visibility = View.VISIBLE
        status.text = message
        button.visibility = View.VISIBLE
        button.setText(actionLabel)
        button.setOnClickListener { action() }
    }

    private fun <T> runInBackground(work: () -> T, complete: (Result<T>) -> Unit) {
        working = true
        worker.execute {
            val result = runCatching(work)
            activity.runOnUiThread {
                working = false
                if (!closed) complete(result)
            }
        }
    }

    private companion object {
        const val CHECK_INTERVAL = 15 * 60_000L
    }
}

class UpdateApkProvider : FileProvider()
