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
import java.io.File
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

internal class UpdateCard(
    private val activity: Activity,
    private val source: AppUpdateSource,
    private val worker: ExecutorService = Executors.newSingleThreadExecutor(),
    private val installer: UpdateInstaller = UpdateInstaller.forApp(activity)
) {
    private val panel = activity.findViewById<View>(R.id.update_panel)
    private val status = activity.findViewById<TextView>(R.id.update_status)
    private val button = activity.findViewById<Button>(R.id.update_button)
    private val onInstallationChanged: (UpdateInstaller.State) -> Unit = ::renderInstallation
    private var lastCheck: Long? = null
    private var working = false
    private var resumed = false
    private var closed = false
    private var ready: Pair<AppRelease, File>? = null

    fun onResume() {
        resumed = true
        installer.observe(onInstallationChanged)
        if (installer.isInstalling) {
            renderInstallation(installer.state)
            return
        }
        ready?.let { (release, apk) ->
            installReadyApk(release, apk)
            return
        }
        val previousCheck = lastCheck
        if (!working && (previousCheck == null || SystemClock.elapsedRealtime() - previousCheck >= CHECK_INTERVAL)) {
            check()
        } else if (!working && installer.state == UpdateInstaller.State.Failed) {
            renderInstallation(installer.state)
        }
    }

    fun onPause() {
        resumed = false
        installer.unobserve(onInstallationChanged)
    }

    fun close() {
        onPause()
        closed = true
        worker.shutdownNow()
    }

    private fun check(retryInstall: Boolean = false) {
        if (working || installer.isInstalling) return
        lastCheck = SystemClock.elapsedRealtime()
        panel.visibility = View.GONE
        runInBackground(source::latest) { result ->
            result.onSuccess { release ->
                if (release != null) {
                    if (retryInstall || installer.shouldInstallAutomatically(release.versionCode)) {
                        download(release)
                    } else {
                        show(activity.getString(R.string.update_available, release.title), R.string.update_download) {
                            download(release)
                        }
                    }
                }
            }.onFailure {
                show(activity.getString(R.string.update_check_failed), R.string.update_check_again) {
                    check(retryInstall)
                }
            }
        }
    }

    private fun download(release: AppRelease) {
        if (working || installer.isInstalling) return
        showStatus(R.string.update_downloading)
        runInBackground({ source.download(release) }) { result ->
            result.onSuccess { apk ->
                ready = release to apk
                if (resumed) installReadyApk(release, apk)
            }.onFailure {
                show(activity.getString(R.string.update_download_failed), R.string.update_retry) {
                    download(release)
                }
            }
        }
    }

    private fun installReadyApk(release: AppRelease, apk: File) {
        if (!apk.isFile) {
            ready = null
            show(activity.getString(R.string.update_download_failed), R.string.update_retry) {
                download(release)
            }
            return
        }
        if (!activity.packageManager.canRequestPackageInstalls()) {
            show(activity.getString(R.string.update_permission_needed), R.string.update_allow_installation) {
                open(
                    Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.fromParts("package", activity.packageName, null))
                )
            }
            return
        }
        ready = null
        installer.install(apk, release.versionCode)
    }

    private fun renderInstallation(state: UpdateInstaller.State) {
        when (state) {
            UpdateInstaller.State.Idle -> panel.visibility = View.GONE
            is UpdateInstaller.State.Installing -> showStatus(R.string.update_installing)
            is UpdateInstaller.State.Approval -> {
                show(activity.getString(R.string.update_confirmation_needed), R.string.update_install) {
                    open(state.intent)
                }
                if (resumed && !state.shown) {
                    state.shown = true
                    open(state.intent)
                }
            }
            UpdateInstaller.State.Failed -> {
                show(activity.getString(R.string.update_install_failed), R.string.update_retry) {
                    check(retryInstall = true)
                }
            }
        }
    }

    private fun open(intent: Intent) {
        try {
            activity.startActivity(intent)
        } catch (_: ActivityNotFoundException) {
            status.setText(R.string.update_screen_unavailable)
        } catch (_: SecurityException) {
            status.setText(R.string.update_screen_unavailable)
        }
    }

    private fun showStatus(message: Int) {
        panel.visibility = View.VISIBLE
        status.setText(message)
        button.visibility = View.GONE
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
