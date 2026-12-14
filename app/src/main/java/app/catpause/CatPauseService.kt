package app.catpause

import android.accessibilityservice.AccessibilityService
import android.annotation.SuppressLint
import android.app.KeyguardManager
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.graphics.PixelFormat
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import android.util.Log
import android.view.ContextThemeWrapper
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.WindowInsets
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.widget.Toast

class CatPauseService : AccessibilityService() {
    private val handler = Handler(Looper.getMainLooper())
    private val session = UsageSession()
    private val deadline = Runnable { checkDeadline() }
    private lateinit var preferences: PausePreferences
    private lateinit var windows: WindowManager
    private var connected = false
    private var homePackage: String? = null
    private var activeTarget: String? = null
    private var overlay: View? = null

    private val changed = SharedPreferences.OnSharedPreferenceChangeListener { _, _ ->
        resetSession()
    }
    private val screenOff = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            resetSession()
        }
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        disconnect()
        preferences = PausePreferences(this)
        windows = getSystemService(WINDOW_SERVICE) as WindowManager
        homePackage = packageManager.defaultHomePackage()
        val filter = IntentFilter(Intent.ACTION_SCREEN_OFF)
        if (Build.VERSION.SDK_INT >= 33) {
            registerReceiver(screenOff, filter, Context.RECEIVER_NOT_EXPORTED)
        } else {
            registerReceiver(screenOff, filter)
        }
        preferences.storage.registerOnSharedPreferenceChangeListener(changed)
        connected = true
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent) {
        if (!connected || !preferences.enabled) return
        if (event.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return
        val source = event.packageName?.toString() ?: return
        val windowClass = event.className?.toString() ?: return

        if (!screenIsAvailable()) {
            resetSession()
            return
        }
        if (windowClass == "android.widget.Toast") return

        val now = SystemClock.elapsedRealtime()
        if (source == SYSTEM_UI_PACKAGE) {
            // The notification shade can temporarily take focus while the target stays in place.
            session.pause(now)
            handler.removeCallbacks(deadline)
            removeOverlay()
            return
        }
        if (source == homePackage) {
            resetSession()
            return
        }
        val limit = preferences.limitFor(source)
        if (limit == null && activeTarget == null) return
        if (!isActivity(source, windowClass)) return

        if (source != activeTarget) {
            resetSession()
            if (limit == null) return
            activeTarget = source
        }
        session.enter(now)
        checkDeadline()
    }

    private fun isActivity(source: String, className: String): Boolean {
        return try {
            // Keyboard, popup, pane and overlay events can also be WINDOW_STATE_CHANGED.
            // Use the package and class metadata to identify activities without reading the view tree.
            packageManager.getActivityInfo(ComponentName(source, className), 0)
            true
        } catch (_: PackageManager.NameNotFoundException) {
            false
        }
    }

    private fun screenIsAvailable(): Boolean {
        return getSystemService(PowerManager::class.java).isInteractive &&
            !getSystemService(KeyguardManager::class.java).isKeyguardLocked
    }

    private fun checkDeadline() {
        handler.removeCallbacks(deadline)
        if (!connected || !preferences.enabled) return
        if (!screenIsAvailable()) {
            resetSession()
            return
        }
        val limit = activeTarget?.let(preferences::limitFor) ?: return
        val remaining = session.remaining(SystemClock.elapsedRealtime(), limit * 1_000L) ?: return
        if (remaining > 0L) {
            handler.postDelayed(deadline, remaining)
        } else {
            showOverlay()
        }
    }

    private fun showOverlay() {
        if (overlay != null) return
        val theme = ContextThemeWrapper(this, R.style.Theme_CatPause)
        // WindowManager supplies the root layout parameters when it attaches the overlay.
        @SuppressLint("InflateParams")
        val view = LayoutInflater.from(theme).inflate(R.layout.pause_overlay, null)
        view.accessibilityPaneTitle = getString(R.string.pause_title)
        view.findViewById<HoldButton>(R.id.home_button).onConfirmed = {
            val sent = performGlobalAction(GLOBAL_ACTION_HOME)
            session.acknowledgeInterruption()
            removeOverlay()
            if (!sent) Toast.makeText(this, R.string.home_unavailable, Toast.LENGTH_LONG).show()
        }

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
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
            session.acknowledgeInterruption()
            Log.w(TAG, "Unable to show the pause overlay", error)
        } catch (error: WindowManager.InvalidDisplayException) {
            session.acknowledgeInterruption()
            Log.w(TAG, "Unable to show the pause overlay", error)
        }
    }

    private fun removeOverlay() {
        val view = overlay ?: return
        overlay = null
        windows.removeViewImmediate(view)
    }

    private fun resetSession() {
        handler.removeCallbacks(deadline)
        session.reset()
        activeTarget = null
        removeOverlay()
    }

    private fun disconnect() {
        if (!connected) return
        connected = false
        preferences.storage.unregisterOnSharedPreferenceChangeListener(changed)
        unregisterReceiver(screenOff)
        resetSession()
    }

    override fun onInterrupt() {
        resetSession()
    }

    override fun onUnbind(intent: Intent?): Boolean {
        disconnect()
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        disconnect()
        super.onDestroy()
    }

    private companion object {
        const val TAG = "CatPauseService"
        const val SYSTEM_UI_PACKAGE = "com.android.systemui"
    }
}
