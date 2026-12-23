package app.catpause

import android.app.AppOpsManager
import android.app.KeyguardManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.SharedPreferences
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.os.Process
import android.os.SystemClock
import android.provider.Settings
import app.catpause.application.MonitorUseCase
import app.catpause.infrastructure.PausePreferences
import app.catpause.infrastructure.UsageEventReader
import app.catpause.presentation.CatOverlayController

class UsageMonitorService : Service() {
    private val handler = Handler(Looper.getMainLooper())
    private val overlay by lazy { CatOverlayController(this, preferences.focusMode) }
    private val monitor by lazy { MonitorUseCase(overlay) }
    private lateinit var reader: UsageEventReader
    private val poll = Runnable { pollForegroundApp() }
    private val retryUnlock = Runnable {
        if (running && screenIsAvailable()) handler.post(poll)
    }
    private lateinit var preferences: PausePreferences
    private var running = false

    private val changed = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
        if (key == PausePreferences.FOCUS_MODE) {
            overlay.focusMode = preferences.focusMode
            return@OnSharedPreferenceChangeListener
        }
        restartPolling()
        if (!preferences.enabled || preferences.activeLimits.isEmpty()) stopSelf()
    }

    private val screenState = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            val unlock = intent.action == Intent.ACTION_USER_PRESENT
            if (unlock && handler.hasCallbacks(poll) && screenIsAvailable()) return
            restartPolling(retryIfLocked = unlock)
        }
    }

    override fun onCreate() {
        super.onCreate()
        preferences = PausePreferences(this)
        reader = UsageEventReader(this)
        preferences.storage.registerOnSharedPreferenceChangeListener(changed)
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_OFF)
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_USER_PRESENT)
        }
        if (Build.VERSION.SDK_INT >= 33) {
            registerReceiver(screenState, filter, Context.RECEIVER_NOT_EXPORTED)
        } else {
            registerReceiver(screenState, filter)
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (!preferences.enabled || preferences.activeLimits.isEmpty() || !hasMonitoringPermissions()) {
            stopSelf(startId)
            return START_NOT_STICKY
        }
        if (!running) {
            startForeground(NOTIFICATION_ID, monitoringNotification())
            running = true
            restartPolling()
        } else if (!handler.hasCallbacks(poll) && screenIsAvailable()) {
            // The service can outlive its last unlock retry. Resume without resetting timers.
            handler.removeCallbacks(retryUnlock)
            handler.post(poll)
        }
        return START_STICKY
    }

    override fun onDestroy() {
        running = false
        restartPolling()
        unregisterReceiver(screenState)
        preferences.storage.unregisterOnSharedPreferenceChangeListener(changed)
        stopForeground(STOP_FOREGROUND_REMOVE)
        super.onDestroy()
    }

    private fun restartPolling(retryIfLocked: Boolean = false) {
        handler.removeCallbacks(retryUnlock)
        handler.removeCallbacks(poll)
        reader.restart()
        monitor.configure(preferences.activeLimits)
        if (!running) return
        if (screenIsAvailable()) {
            handler.post(poll)
        } else if (retryIfLocked) {
            // Allow one more check if the unlock broadcast preceded the keyguard update.
            handler.postDelayed(retryUnlock, UNLOCK_RETRY_MILLIS)
        }
    }

    private fun pollForegroundApp() {
        if (!running) return
        if (!preferences.enabled || !hasMonitoringPermissions()) {
            monitor.reset()
            stopSelf()
            return
        }
        if (!screenIsAvailable()) {
            restartPolling()
            return
        }

        val now = SystemClock.elapsedRealtime()
        val observedAt = reader.read(System.currentTimeMillis(), now, monitor::onEvent)
        monitor.tick(observedAt, now)
        handler.postDelayed(poll, POLL_MILLIS)
    }

    private fun screenIsAvailable(): Boolean =
        getSystemService(PowerManager::class.java).isInteractive &&
            !getSystemService(KeyguardManager::class.java).isKeyguardLocked

    private fun monitoringNotification(): Notification {
        val channel = NotificationChannel(
            CHANNEL_ID, getString(R.string.monitoring), NotificationManager.IMPORTANCE_LOW
        )
        getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        val openSettings = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        return Notification.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentTitle(getString(R.string.app_name))
            .setContentText(getString(R.string.monitoring_active))
            .setContentIntent(openSettings)
            .setOngoing(true)
            .build()
    }

    private companion object {
        const val NOTIFICATION_ID = 1
        const val CHANNEL_ID = "app-monitor"
        const val UNLOCK_RETRY_MILLIS = 3_000L
        const val POLL_MILLIS = 1_000L
    }
}

internal fun Context.hasUsageAccess(): Boolean =
    getSystemService(AppOpsManager::class.java)
        .checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), packageName) ==
        AppOpsManager.MODE_ALLOWED

internal fun Context.hasMonitoringPermissions(): Boolean =
    hasUsageAccess() && Settings.canDrawOverlays(this)
