package app.catpause

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.os.Build
import android.os.Handler
import android.os.Looper
import java.io.File
import java.util.concurrent.Executor
import java.util.concurrent.Executors

internal class UpdateInstaller(
    context: Context,
    private val worker: Executor = Executors.newSingleThreadExecutor()
) {
    private val app = context.applicationContext
    private val packages = app.packageManager.packageInstaller
    private val preferences = app.getSharedPreferences("app-updates", Context.MODE_PRIVATE)
    private val main = Handler(Looper.getMainLooper())
    private val observers = mutableSetOf<(State) -> Unit>()

    sealed interface State {
        data object Idle : State
        data class Installing(val sessionId: Int) : State
        data class Approval(val sessionId: Int, val intent: Intent) : State {
            var shown = false
        }
        data object Failed : State
    }

    var state: State = State.Idle
        private set

    private val activeSession: Int?
        get() = when (val current = state) {
            is State.Installing -> current.sessionId
            is State.Approval -> current.sessionId
            else -> null
        }

    val isInstalling: Boolean get() = activeSession != null

    fun shouldInstallAutomatically(versionCode: Long): Boolean =
        versionCode > preferences.getLong("attempted_version", 0L)

    fun observe(observer: (State) -> Unit) {
        observers += observer
    }

    fun unobserve(observer: (State) -> Unit) {
        observers -= observer
    }

    fun install(apk: File, versionCode: Long) {
        if (isInstalling) return
        val sessionId = runCatching {
            // A previous process may have left an unconfirmed session for this app.
            packages.mySessions.filter { it.appPackageName == app.packageName }
                .forEach { packages.abandonSession(it.sessionId) }
            val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL).apply {
                setAppPackageName(app.packageName)
                setSize(apk.length())
                if (Build.VERSION.SDK_INT >= 31) {
                    setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED)
                }
            }
            packages.createSession(params)
        }.getOrElse {
            update(State.Failed)
            return
        }
        preferences.edit().putLong("attempted_version", versionCode).apply()
        update(State.Installing(sessionId))
        worker.execute {
            runCatching { commit(apk, sessionId) }.onFailure {
                runCatching { packages.abandonSession(sessionId) }
                main.post { if (activeSession == sessionId) update(State.Failed) }
            }
        }
    }

    private fun commit(apk: File, sessionId: Int) {
        packages.openSession(sessionId).use { session ->
            session.openWrite("base.apk", 0, apk.length()).use { output ->
                apk.inputStream().use { it.copyTo(output) }
                session.fsync(output)
            }
            val result = Intent(app, UpdateInstallReceiver::class.java)
                .setAction(RESULT_ACTION)
                .putExtra(PackageInstaller.EXTRA_SESSION_ID, sessionId)
            // PackageInstaller adds its status and, when needed, the system confirmation intent.
            val flags = if (Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else 0
            val callback = PendingIntent.getBroadcast(app, sessionId, result, flags)
            try {
                session.commit(callback.intentSender)
            } catch (error: Exception) {
                callback.cancel()
                throw error
            }
        }
    }

    fun onResult(result: Intent) {
        val sessionId = result.getIntExtra(PackageInstaller.EXTRA_SESSION_ID, -1)
        if (result.action != RESULT_ACTION || activeSession != sessionId) return
        when (result.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)) {
            PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                val approval = confirmation(result)
                if (approval == null) {
                    update(State.Failed)
                } else {
                    update(State.Approval(sessionId, approval))
                }
            }
            PackageInstaller.STATUS_SUCCESS -> update(State.Idle)
            else -> update(State.Failed)
        }
    }

    private fun confirmation(result: Intent): Intent? = if (Build.VERSION.SDK_INT >= 33) {
        result.getParcelableExtra(Intent.EXTRA_INTENT, Intent::class.java)
    } else {
        @Suppress("DEPRECATION")
        result.getParcelableExtra(Intent.EXTRA_INTENT)
    }

    private fun update(next: State) {
        state = next
        observers.toList().forEach { it(next) }
    }

    companion object {
        const val RESULT_ACTION = "app.catpause.UPDATE_INSTALL_RESULT"
        private var shared: UpdateInstaller? = null

        fun forApp(context: Context): UpdateInstaller =
            shared ?: UpdateInstaller(context).also { shared = it }
    }
}

class UpdateInstallReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        UpdateInstaller.forApp(context).onResult(intent)
    }
}
