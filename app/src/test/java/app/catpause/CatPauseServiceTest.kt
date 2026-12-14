package app.catpause

import android.accessibilityservice.AccessibilityService
import android.app.AlertDialog
import android.app.KeyguardManager
import android.content.ComponentName
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.widget.Button
import java.time.Duration
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.android.controller.ServiceController
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.annotation.LooperMode
import org.robolectric.shadow.api.Shadow
import org.robolectric.shadows.ShadowAlertDialog
import org.robolectric.shadows.ShadowWindowManagerImpl
import org.robolectric.util.ReflectionHelpers

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
@GraphicsMode(GraphicsMode.Mode.LEGACY)
@LooperMode(LooperMode.Mode.PAUSED)
class CatPauseServiceTest {
    private lateinit var controller: ServiceController<CatPauseService>
    private lateinit var service: CatPauseService
    private lateinit var preferences: PausePreferences

    @Before
    fun setUp() {
        controller = Robolectric.buildService(CatPauseService::class.java).create()
        service = controller.get()
        preferences = PausePreferences(service).apply {
            target = TARGET_APP.packageName
            limitSeconds = 60
            enabled = true
        }
        shadowOf(service.packageManager).addActivityIfNotPresent(TARGET_APP)
        shadowOf(service.packageManager).addActivityIfNotPresent(OTHER_APP)
        shadowOf(service.getSystemService(PowerManager::class.java)).turnScreenOn(true)
        shadowOf(service.getSystemService(KeyguardManager::class.java)).setKeyguardLocked(false)
        ReflectionHelpers.callInstanceMethod<Unit>(service, "onServiceConnected")
    }

    @After
    fun tearDown() {
        if (::controller.isInitialized) controller.destroy()
    }

    @Test
    fun notificationShadePausesUntilTheTargetReturnsThenUsesTheRemainingTime() {
        openWindow(TARGET_APP)
        advance(20_000)

        openWindow(NOTIFICATION_SHADE)
        advance(90_000)
        assertTrue(overlays().isEmpty())

        openWindow(TARGET_APP)
        advance(39_999)
        assertTrue(overlays().isEmpty())
        advance(1)
        assertEquals(1, overlays().size)
    }

    @Test
    fun openingAnotherAppDiscardsThePreviousTime() {
        openWindow(TARGET_APP)
        advance(50_000)
        openWindow(OTHER_APP)
        advance(60_000)
        assertTrue(overlays().isEmpty())

        openWindow(TARGET_APP)
        advance(59_999)
        assertTrue(overlays().isEmpty())
        advance(1)
        assertEquals(1, overlays().size)
    }

    @Test
    fun aSystemToastDoesNotPauseTheCountdown() {
        openWindow(TARGET_APP)
        advance(20_000)
        openWindow(SYSTEM_TOAST)
        advance(40_000)
        assertEquals(1, overlays().size)
    }

    @Test
    fun turningTheScreenOffCancelsThePendingOverlayAndResetsTheTimer() {
        openWindow(TARGET_APP)
        advance(50_000)
        val power = shadowOf(service.getSystemService(PowerManager::class.java))
        power.turnScreenOn(false)
        advance(1)
        assertTrue(overlays().isEmpty())

        power.turnScreenOn(true)
        openWindow(TARGET_APP)
        advance(59_999)
        assertTrue(overlays().isEmpty())
        advance(1)
        assertEquals(1, overlays().size)
    }

    @Test
    fun disablingMonitoringCancelsTheCountdownAndIgnoresLaterEvents() {
        openWindow(TARGET_APP)
        advance(45_000)
        preferences.enabled = false
        advance(60_000)
        openWindow(TARGET_APP)
        advance(60_000)
        assertTrue(overlays().isEmpty())
    }

    @Test
    fun aThirtySecondLimitDisplaysTheCatAtThirtySeconds() {
        val settings = Robolectric.buildActivity(MainActivity::class.java).setup()
        try {
            val limit = settings.get().findViewById<Button>(R.id.limit_button)
            limit.performClick()
            ShadowAlertDialog.getLatestAlertDialog().getButton(AlertDialog.BUTTON_NEUTRAL).performClick()
            shadowOf(Looper.getMainLooper()).idle()
            assertEquals("30秒", limit.text.toString())
        } finally {
            settings.pause().stop().destroy()
        }

        openWindow(TARGET_APP)
        advance(29_999)
        assertTrue(overlays().isEmpty())
        advance(1)
        assertEquals(1, overlays().size)
    }

    @Test
    fun aMinuteLimitFromAnOlderVersionKeepsItsDuration() {
        preferences.storage.edit().remove("limit_seconds").putInt("minutes", 2).apply()
        openWindow(TARGET_APP)
        advance(119_999)
        assertTrue(overlays().isEmpty())
        advance(1)
        assertEquals(1, overlays().size)
    }

    @Test
    fun lettingGoBeforeFiveSecondsLeavesTheCatInPlace() {
        openWindow(TARGET_APP)
        advance(60_000)

        val button = overlays().single().findViewById<Button>(R.id.home_button)
        assertEquals("退いてもらう", button.text.toString())
        assertFalse(button.isClickable)
        assertFalse(button.performClick())
        val pressedAt = SystemClock.uptimeMillis()
        touch(button, pressedAt, MotionEvent.ACTION_DOWN)
        advance(4_999)
        touch(button, pressedAt, MotionEvent.ACTION_UP)
        advance(5_000)
        assertTrue(globalActions().isEmpty())
        assertEquals(1, overlays().size)
    }

    @Test
    fun holdingTheOverlayButtonRequestsHomeAndDismissesTheOverlay() {
        openWindow(TARGET_APP)
        advance(59_999)
        assertTrue(overlays().isEmpty())
        advance(1)

        val button = overlays().single().findViewById<Button>(R.id.home_button)
        val pressedAt = SystemClock.uptimeMillis()
        touch(button, pressedAt, MotionEvent.ACTION_DOWN)
        advance(4_999)
        assertTrue(globalActions().isEmpty())
        assertEquals(1, overlays().size)
        advance(1)
        assertEquals(listOf(AccessibilityService.GLOBAL_ACTION_HOME), globalActions())
        assertTrue(overlays().isEmpty())

        openWindow(TARGET_APP)
        advance(60_000)
        assertTrue(overlays().isEmpty())
    }

    @Test
    fun movingOffTheButtonCancelsTheHold() {
        openWindow(TARGET_APP)
        advance(60_000)
        val button = overlays().single().findViewById<Button>(R.id.home_button)
        val pressedAt = SystemClock.uptimeMillis()
        touch(button, pressedAt, MotionEvent.ACTION_DOWN)
        advance(4_000)
        touch(button, pressedAt, MotionEvent.ACTION_MOVE, x = -1f)
        advance(5_000)
        assertTrue(globalActions().isEmpty())
        assertEquals(1, overlays().size)
    }

    @Test
    fun leavingTheOverlayCancelsAnInProgressHold() {
        openWindow(TARGET_APP)
        advance(60_000)
        val button = overlays().single().findViewById<Button>(R.id.home_button)
        touch(button, SystemClock.uptimeMillis(), MotionEvent.ACTION_DOWN)
        advance(4_000)
        openWindow(OTHER_APP)
        advance(5_000)
        assertTrue(globalActions().isEmpty())
    }

    private fun touch(button: Button, pressedAt: Long, action: Int, x: Float = 1f) {
        val event = MotionEvent.obtain(pressedAt, SystemClock.uptimeMillis(), action, x, 1f, 0)
        try {
            assertTrue(button.dispatchTouchEvent(event))
        } finally {
            event.recycle()
        }
    }

    private fun globalActions() =
        shadowOf(service as AccessibilityService).globalActionsPerformed

    private fun openWindow(component: ComponentName) {
        val event = AccessibilityEvent(AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED).apply {
            packageName = component.packageName
            className = component.className
        }
        service.onAccessibilityEvent(event)
    }

    private fun advance(milliseconds: Long) {
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(milliseconds))
    }

    private fun overlays(): List<View> {
        val windows = service.getSystemService(WindowManager::class.java)
        val manager = Shadow.extract<ShadowWindowManagerImpl>(windows)
        return manager.views.filter {
            (it.layoutParams as? WindowManager.LayoutParams)?.type ==
                WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY
        }
    }

    private companion object {
        val TARGET_APP = ComponentName("example.target", "example.target.MainActivity")
        val OTHER_APP = ComponentName("example.other", "example.other.MainActivity")
        val NOTIFICATION_SHADE = ComponentName("com.android.systemui", "android.widget.FrameLayout")
        val SYSTEM_TOAST = ComponentName("com.android.systemui", "android.widget.Toast")
    }
}
