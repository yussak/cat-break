package app.catpause.presentation

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.View
import android.widget.Button
import android.widget.TextView
import app.catpause.R
import app.catpause.application.AppRelease
import app.catpause.application.AppUpdateSource
import app.catpause.infrastructure.UpdateInstaller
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
    private val handler = Handler(Looper.getMainLooper())
    private val checkWhileOpen = Runnable {
        check()
        scheduleCheck()
    }
    private var working = false
    private var resumed = false
    private var closed = false
    private var installAfterPermission = false
    private data class PreparedUpdate(val release: AppRelease, val apk: File)
    private var ready: PreparedUpdate? = null

    fun onResume() {
        resumed = true
        installer.observe(onInstallationChanged)
        scheduleCheck()
        if (installer.isInstalling) {
            renderInstallation(installer.state)
            return
        }
        if (installAfterPermission) {
            installAfterPermission = false
            val update = ready
            if (update != null && activity.packageManager.canRequestPackageInstalls()) {
                installReadyApk(update)
                return
            }
        }
        check()
    }

    fun onPause() {
        resumed = false
        handler.removeCallbacks(checkWhileOpen)
        installer.unobserve(onInstallationChanged)
    }

    fun close() {
        onPause()
        closed = true
        worker.shutdownNow()
    }

    private fun scheduleCheck() {
        handler.removeCallbacks(checkWhileOpen)
        if (resumed) handler.postDelayed(checkWhileOpen, CHECK_INTERVAL_MILLIS)
    }

    private fun check() {
        if (!resumed || working || installer.isInstalling || installAfterPermission) return
        val previous = ready
        runInBackground(source::latest) complete@{ result ->
            if (ready !== previous || installer.isInstalling || installAfterPermission) return@complete
            result.onSuccess { release ->
                if (release == null) {
                    ready = null
                    panel.visibility = View.GONE
                } else if (previous?.release != release || !previous.apk.isFile) {
                    download(release)
                }
            }.onFailure {
                if (ready == null) {
                    show(activity.getString(R.string.update_check_failed), R.string.update_check_again, ::check)
                }
            }
        }
    }

    private fun download(release: AppRelease) {
        if (working || installer.isInstalling) return
        ready = null
        showStatus(R.string.update_downloading)
        runInBackground({ source.download(release) }) { result ->
            result.onSuccess { apk ->
                val update = PreparedUpdate(release, apk)
                ready = update
                show(activity.getString(R.string.update_available, release.title), R.string.update_apply) {
                    installReadyApk(update)
                }
            }.onFailure {
                show(activity.getString(R.string.update_download_failed), R.string.update_retry) {
                    download(release)
                }
            }
        }
    }

    private fun installReadyApk(update: PreparedUpdate) {
        if (!resumed || ready !== update || installer.isInstalling) return
        if (!update.apk.isFile) {
            download(update.release)
            return
        }
        if (!activity.packageManager.canRequestPackageInstalls()) {
            show(activity.getString(R.string.update_permission_needed), R.string.update_allow_installation) {
                installAfterPermission = open(
                    Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.fromParts("package", activity.packageName, null))
                )
            }
            return
        }
        ready = null
        installer.install(update.apk)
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
                show(activity.getString(R.string.update_install_failed), R.string.update_retry, ::check)
            }
        }
    }

    private fun open(intent: Intent): Boolean {
        try {
            activity.startActivity(intent)
            return true
        } catch (_: ActivityNotFoundException) {
            status.setText(R.string.update_screen_unavailable)
        } catch (_: SecurityException) {
            status.setText(R.string.update_screen_unavailable)
        }
        return false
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
        const val CHECK_INTERVAL_MILLIS = 60_000L
    }
}
