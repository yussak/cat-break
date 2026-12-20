package app.catpause

import android.annotation.SuppressLint
import android.app.AppOpsManager
import android.app.KeyguardManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.ActivityNotFoundException
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.SharedPreferences
import android.graphics.PixelFormat
import android.hardware.display.DisplayManager
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.os.Process
import android.os.SystemClock
import android.provider.Settings
import android.util.Log
import android.view.ContextThemeWrapper
import android.view.Display
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.WindowInsets
import android.view.WindowManager
import android.widget.ImageView
import android.widget.TextView
import android.widget.Toast
import kotlin.math.abs

class UsageMonitorService : Service() {
    private val handler = Handler(Looper.getMainLooper())
    private val sessions = mutableMapOf<String, UsageSession>()
    private val poll = Runnable { pollForegroundApp() }
    private val overlayContext by lazy { createOverlayContext() }
    private val windows by lazy { overlayContext.getSystemService(WindowManager::class.java) }
    private lateinit var preferences: PausePreferences
    private lateinit var usageStats: UsageStatsManager
    private var running = false
    private var queryEnd: Long? = null
    private var lastObservation = 0L

    private val homePackage by lazy { packageManager.defaultHomePackage() }
    private var foreground: ComponentName? = null
    private var activeTarget: String? = null
    private val activeSession: UsageSession?
        get() = activeTarget?.let(sessions::get)
    private var pausedAt: Long? = null
    private var switchedAwayAt: Long? = null
    private var overlay: View? = null

    private val changed = SharedPreferences.OnSharedPreferenceChangeListener { _, _ ->
        sessions.keys.retainAll(preferences.appLimits.keys)
        restartPolling()
        if (!preferences.enabled || preferences.appLimits.isEmpty()) stopSelf()
    }

    private val screenState = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            restartPolling()
        }
    }

    override fun onCreate() {
        super.onCreate()
        preferences = PausePreferences(this)
        usageStats = getSystemService(UsageStatsManager::class.java)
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
        if (!preferences.enabled || preferences.appLimits.isEmpty() || !hasMonitoringPermissions()) {
            stopSelf(startId)
            return START_NOT_STICKY
        }
        if (!running) {
            startForeground(NOTIFICATION_ID, monitoringNotification())
            running = true
            restartPolling()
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

    private fun restartPolling() {
        handler.removeCallbacks(poll)
        queryEnd = null
        resetUsage()
        if (running && screenIsAvailable()) handler.post(poll)
    }

    private fun pollForegroundApp() {
        if (!running) return
        if (!preferences.enabled || !hasMonitoringPermissions()) {
            resetUsage()
            stopSelf()
            return
        }
        if (!screenIsAvailable()) {
            restartPolling()
            return
        }

        // Allow the system time to record a transition before deciding whether to draw a cat.
        val until = System.currentTimeMillis() - EVENT_DELAY_MILLIS
        val now = SystemClock.elapsedRealtime()
        val observedAt = now - EVENT_DELAY_MILLIS
        val previousEnd = queryEnd
        if (previousEnd != null &&
            abs((until - previousEnd) - (observedAt - lastObservation)) > CLOCK_JUMP_MILLIS
        ) {
            queryEnd = null
            resetUsage()
        }
        val from = queryEnd
        if (until > (from ?: 0L)) {
            val events = usageStats.queryEvents(from ?: (until - INITIAL_LOOKBACK_MILLIS), until)
            if (events == null) {
                queryEnd = null
                resetUsage()
            } else {
                val event = UsageEvents.Event()
                while (events.hasNextEvent() && events.getNextEvent(event)) {
                    // The initial query selects the foreground app, then starts a fresh session.
                    val eventTime = if (from == null) observedAt else {
                        (observedAt - (until - event.timeStamp)).coerceAtLeast(lastObservation)
                    }
                    applyEvent(event, eventTime)
                }
                queryEnd = until
                lastObservation = observedAt
            }
        }

        confirmAppSwitch(observedAt)
        val target = activeTarget
        val session = activeSession
        val limit = target?.let(preferences::limitFor)
        var breakRemaining = session?.breakRemaining(now) ?: 0L
        if (session != null && limit != null && foreground?.packageName == target) {
            if (breakRemaining == 0L && session.remaining(observedAt, limit * 1_000L) == 0L) {
                session.startBreak(now, BREAK_DURATION_MILLIS)
                breakRemaining = BREAK_DURATION_MILLIS
            }
            if (breakRemaining > 0L) showOverlay(session, breakRemaining)
        }
        val leftForeground = foreground == null &&
            pausedAt?.let { observedAt - it >= TRANSITION_GRACE_MILLIS } == true
        if (breakRemaining == 0L || leftForeground) {
            removeOverlay()
        }
        handler.postDelayed(poll, POLL_MILLIS)
    }

    private fun applyEvent(event: UsageEvents.Event, time: Long) {
        confirmAppSwitch(time)
        when (event.eventType) {
            UsageEvents.Event.SCREEN_NON_INTERACTIVE, UsageEvents.Event.KEYGUARD_SHOWN -> {
                resetUsage()
            }
            UsageEvents.Event.ACTIVITY_RESUMED -> {
                val app = event.packageName ?: return
                if (app == homePackage) {
                    activeSession?.pause(time)
                    foreground = null
                    leaveTarget()
                    return
                }
                foreground = ComponentName(app, event.className.orEmpty())
                when {
                    activeTarget == null -> startTracking(app, time)
                    app == activeTarget -> {
                        // A brief gap between screens of the same app counts as continuous use.
                        val resumeFrom = pausedAt?.takeIf { time - it < TRANSITION_GRACE_MILLIS } ?: time
                        activeSession?.enter(resumeFrom)
                        pausedAt = null
                        switchedAwayAt = null
                    }
                    preferences.limitFor(app) != null -> {
                        activeSession?.pause(time)
                        leaveTarget()
                        startTracking(app, time)
                    }
                    else -> {
                        pauseTracking(time)
                        if (switchedAwayAt == null) switchedAwayAt = time
                        removeOverlay()
                    }
                }
            }
            UsageEvents.Event.ACTIVITY_PAUSED -> {
                val app = event.packageName ?: return
                if (foreground == ComponentName(app, event.className.orEmpty())) {
                    foreground = null
                    if (app == activeTarget) pauseTracking(time)
                }
            }
        }
    }

    private fun startTracking(app: String, time: Long) {
        if (preferences.limitFor(app) == null) return
        activeTarget = app
        sessions.getOrPut(app, ::UsageSession).enter(time)
    }

    private fun pauseTracking(time: Long) {
        if (pausedAt != null) return
        pausedAt = time
        activeSession?.pause(time)
    }

    private fun confirmAppSwitch(time: Long) {
        val away = switchedAwayAt ?: return
        if (time - away < TRANSITION_GRACE_MILLIS) return
        leaveTarget()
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

    private fun createOverlayContext(): Context {
        if (Build.VERSION.SDK_INT < 30) return this
        val display = getSystemService(DisplayManager::class.java).getDisplay(Display.DEFAULT_DISPLAY)
            ?: return this
        return createDisplayContext(display)
            .createWindowContext(WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY, null)
    }

    private fun showOverlay(session: UsageSession, breakRemaining: Long) {
        overlay?.let { view ->
            updateBreakCountdown(view, breakRemaining)
            return
        }
        val theme = ContextThemeWrapper(overlayContext, R.style.Theme_CatPause)
        // WindowManager supplies the root layout parameters when it attaches the overlay.
        @SuppressLint("InflateParams")
        val view = LayoutInflater.from(theme).inflate(R.layout.pause_overlay, null)
        view.accessibilityPaneTitle = getString(R.string.app_name)
        view.findViewById<ImageView>(R.id.break_cat).setImageResource(CAT_DRAWABLES.random())
        updateBreakCountdown(view, breakRemaining)
        view.findViewById<HoldButton>(R.id.move_cat_button).onConfirmed = {
            session.acknowledgeInterruption()
            try {
                startActivity(
                    Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                )
            } catch (_: ActivityNotFoundException) {
                Toast.makeText(this, R.string.home_unavailable, Toast.LENGTH_LONG).show()
            } catch (_: SecurityException) {
                Toast.makeText(this, R.string.home_unavailable, Toast.LENGTH_LONG).show()
            } finally {
                removeOverlay()
            }
        }

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.OPAQUE
        ).apply {
            gravity = Gravity.CENTER
            title = getString(R.string.app_name)
            if (Build.VERSION.SDK_INT >= 30) {
                fitInsetsTypes = WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout()
            }
        }
        try {
            windows.addView(view, params)
            overlay = view
        } catch (error: WindowManager.BadTokenException) {
            Log.w(TAG, "Unable to show the break overlay", error)
        } catch (error: WindowManager.InvalidDisplayException) {
            Log.w(TAG, "Unable to show the break overlay", error)
        } catch (error: SecurityException) {
            Log.w(TAG, "Unable to show the break overlay", error)
        }
    }

    private fun updateBreakCountdown(view: View, remainingMillis: Long) {
        val seconds = (remainingMillis + 999L) / 1_000L
        view.findViewById<TextView>(R.id.break_countdown).text =
            getString(R.string.break_countdown, seconds / 60L, seconds % 60L)
    }

    private fun removeOverlay() {
        val view = overlay ?: return
        overlay = null
        windows.removeViewImmediate(view)
    }

    private fun leaveTarget() {
        activeSession?.finishVisit()
        activeTarget = null
        pausedAt = null
        switchedAwayAt = null
        removeOverlay()
    }

    private fun resetUsage() {
        foreground = null
        sessions.values.forEach(UsageSession::resetUsage)
        leaveTarget()
    }

    private companion object {
        const val TAG = "UsageMonitorService"
        const val NOTIFICATION_ID = 1
        const val CHANNEL_ID = "app-monitor"
        const val POLL_MILLIS = 1_000L
        const val BREAK_DURATION_MILLIS = 5 * 60_000L
        const val TRANSITION_GRACE_MILLIS = 1_000L
        const val EVENT_DELAY_MILLIS = 250L
        const val INITIAL_LOOKBACK_MILLIS = 15_000L
        const val CLOCK_JUMP_MILLIS = 2_000L
        val CAT_DRAWABLES = intArrayOf(
            R.drawable.cat_tabby,
            R.drawable.cat_calico,
            R.drawable.cat_tuxedo,
            R.drawable.cat_tortoiseshell
        )
    }
}

internal fun Context.hasUsageAccess(): Boolean =
    getSystemService(AppOpsManager::class.java)
        .checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), packageName) ==
        AppOpsManager.MODE_ALLOWED

internal fun Context.hasMonitoringPermissions(): Boolean =
    hasUsageAccess() && Settings.canDrawOverlays(this)
