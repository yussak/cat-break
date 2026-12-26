package app.catpause.integration

import android.app.AlertDialog
import android.app.AppOpsManager
import android.app.KeyguardManager
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.ComponentName
import android.content.Intent
import android.content.pm.ResolveInfo
import android.media.MediaMetadata
import android.media.session.MediaSession
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.os.Looper
import android.os.PowerManager
import android.os.Process
import android.os.SystemClock
import android.text.InputType
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.Button
import android.widget.EditText
import android.widget.ImageView
import android.widget.ListView
import android.widget.Switch
import android.widget.TextView
import app.catpause.MainActivity
import app.catpause.R
import app.catpause.UsageMonitorService
import app.catpause.application.AppRelease
import app.catpause.application.AppUpdateSource
import app.catpause.infrastructure.PausePreferences
import app.catpause.infrastructure.playingYouTubeTitle
import java.time.Duration
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.android.controller.ServiceController
import org.robolectric.annotation.Config
import org.robolectric.annotation.Implementation
import org.robolectric.annotation.Implements
import org.robolectric.shadows.ShadowUsageStatsManager
import org.robolectric.annotation.GraphicsMode
import org.robolectric.annotation.LooperMode
import org.robolectric.shadow.api.Shadow
import org.robolectric.shadows.ShadowAlertDialog
import org.robolectric.shadows.ShadowSettings
import org.robolectric.shadows.ShadowUsageStatsManager.EventBuilder
import org.robolectric.shadows.ShadowWindowManagerImpl

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], instrumentedPackages = ["app.catpause"])
@GraphicsMode(GraphicsMode.Mode.LEGACY)
@LooperMode(LooperMode.Mode.PAUSED)
class UsageMonitorServiceTest {
    private lateinit var controller: ServiceController<UsageMonitorService>
    private lateinit var service: UsageMonitorService
    private lateinit var preferences: PausePreferences

    @Before
    fun setUp() {
        // Robolectric starts its wall clock near zero, before the monitor's lookback window.
        advance(30_000)
        controller = Robolectric.buildService(UsageMonitorService::class.java).create()
        service = controller.get()
        preferences = PausePreferences(service).apply {
            setLimit(TARGET_APP.packageName, 60)
            enabled = true
        }
        shadowOf(service.packageManager).addActivityIfNotPresent(TARGET_APP)
        shadowOf(service.packageManager).addActivityIfNotPresent(OTHER_APP)
        shadowOf(service.getSystemService(PowerManager::class.java)).turnScreenOn(true)
        shadowOf(service.getSystemService(KeyguardManager::class.java)).setKeyguardLocked(false)
        usageAccess(AppOpsManager.MODE_ALLOWED)
        ShadowSettings.setCanDrawOverlays(true)
        controller.startCommand(0, 1)
        advance(0)
        assertTrue(shadowOf(service).isLastForegroundNotificationAttached)
    }

    @After
    fun tearDown() {
        if (::controller.isInitialized) controller.destroy()
    }

    @Test
    fun `a paused activity resumes with its remaining time`() {
        openWindow(TARGET_APP)
        advance(19_000)
        recordEvent(TARGET_APP, UsageEvents.Event.ACTIVITY_PAUSED)
        advance(90_000)
        assertTrue(overlays().isEmpty())

        openWindow(TARGET_APP)
        assertCatAfter(40_000)
    }

    @Test
    fun `rapid video transitions count as continuous use`() {
        preferences.setLimit(TARGET_APP.packageName, 10)
        openWindow(TARGET_APP)

        var video = TARGET_APP
        repeat(4) { index ->
            advance(1_400)
            recordEvent(video, UsageEvents.Event.ACTIVITY_PAUSED)
            advance(120)
            recordEvent(OTHER_APP, UsageEvents.Event.ACTIVITY_RESUMED)
            advance(200)
            recordEvent(OTHER_APP, UsageEvents.Event.ACTIVITY_PAUSED)
            advance(150)
            video = ComponentName(TARGET_APP.packageName, "VideoActivity$index")
            recordEvent(video, UsageEvents.Event.ACTIVITY_RESUMED)
            advance(130)
        }
        assertTrue(overlays().isEmpty())

        advance(800)
        recordEvent(video, UsageEvents.Event.ACTIVITY_PAUSED)
        advance(500)
        recordEvent(TARGET_APP, UsageEvents.Event.ACTIVITY_RESUMED)
        advance(700)
        assertEquals(1, overlays().size)
    }

    @Test
    fun `a brief pause in the target app keeps the cat visible`() {
        preferences.landscapeMode = false
        preferences.setLimit(TARGET_APP.packageName, 10)
        openWindow(TARGET_APP)
        assertCatAfter(10_000)
        val cat = overlays().single()
        val image = cat.findViewById<ImageView>(R.id.break_cat)
        val shownCat = checkNotNull(image.drawable)
        assertTrue(shadowOf(shownCat).createdFromResId in setOf(
            R.drawable.break_guitar,
            R.drawable.break_guitar_tortoiseshell,
            R.drawable.break_guitar_calico,
            R.drawable.break_piano_tuxedo,
            R.drawable.break_game_tabby,
            R.drawable.break_game_calico,
            R.drawable.break_game_tuxedo,
            R.drawable.break_game_tortoiseshell,
            R.drawable.break_reading_tabby,
            R.drawable.break_reading_calico,
            R.drawable.break_reading_tuxedo,
            R.drawable.break_reading_tortoiseshell,
            R.drawable.cat_tabby,
            R.drawable.cat_calico,
            R.drawable.cat_tuxedo,
            R.drawable.cat_tortoiseshell
        ))

        advance(600)
        recordEvent(TARGET_APP, UsageEvents.Event.ACTIVITY_PAUSED)
        advance(400)
        assertEquals(cat, overlays().single())

        openWindow(TARGET_APP)
        assertEquals(cat, overlays().single())
        assertSame(shownCat, image.drawable)
    }

    @Test
    fun `returning from the home screen resumes the previous countdown`() {
        registerHome()
        openWindow(TARGET_APP)
        advance(50_000)
        openWindow(HOME_APP)
        advance(60_000)
        assertTrue(overlays().isEmpty())

        openWindow(TARGET_APP)
        assertCatAfter(9_000)
    }

    @Test
    fun `opening an unmonitored app pauses the previous countdown`() {
        openWindow(TARGET_APP)
        advance(50_000)
        openWindow(OTHER_APP)
        advance(60_000)
        assertTrue(overlays().isEmpty())

        openWindow(TARGET_APP)
        assertCatAfter(9_000)
    }

    @Test
    fun `each monitored app tracks its own usage`() {
        preferences.setLimit(TARGET_APP.packageName, 300)
        preferences.setLimit(OTHER_APP.packageName, 600)
        openWindow(TARGET_APP)
        advance(239_000)
        assertTrue(overlays().isEmpty())

        openWindow(OTHER_APP)
        assertCatAfter(600_000)

        openWindow(TARGET_APP)
        assertTrue(overlays().isEmpty())
        assertCatAfter(60_000)
    }

    @Test
    fun `events unrelated to activity transitions do not pause the countdown`() {
        openWindow(TARGET_APP)
        advance(20_000)
        recordEvent(OTHER_APP, UsageEvents.Event.USER_INTERACTION)
        advance(40_000)
        assertEquals(1, overlays().size)
    }

    @Test
    fun `revoking usage access removes the overlay`() {
        openWindow(TARGET_APP)
        advance(60_000)
        assertEquals(1, overlays().size)

        usageAccess(AppOpsManager.MODE_IGNORED)
        advance(1_000)
        assertTrue(overlays().isEmpty())
        assertTrue(shadowOf(service).isStoppedBySelf)
    }

    @Test
    fun `revoking overlay access prevents the cat from appearing`() {
        openWindow(TARGET_APP)
        advance(20_000)

        ShadowSettings.setCanDrawOverlays(false)
        advance(60_000)
        assertTrue(overlays().isEmpty())
    }

    @Test
    fun `monitoring resumes on the next poll after keyguard release`() {
        preferences.setLimit(TARGET_APP.packageName, 5)
        val keyguard = shadowOf(service.getSystemService(KeyguardManager::class.java))
        keyguard.setKeyguardLocked(true)
        advance(1_000)
        service.sendBroadcast(Intent(Intent.ACTION_USER_PRESENT))
        advance(1_000)
        keyguard.setKeyguardLocked(false)
        openWindow(TARGET_APP)
        assertCatAfter(5_000)
    }

    @Test
    fun `an unlock broadcast preserves the countdown when polling is already active`() {
        preferences.setLimit(TARGET_APP.packageName, 5)
        openWindow(TARGET_APP)
        advance(2_000)
        service.sendBroadcast(Intent(Intent.ACTION_USER_PRESENT))
        assertCatAfter(3_000)
    }

    @Test
    fun `starting the service again during a delayed unlock keeps polling`() {
        preferences.setLimit(TARGET_APP.packageName, 5)
        val keyguard = shadowOf(service.getSystemService(KeyguardManager::class.java))
        keyguard.setKeyguardLocked(true)
        advance(1_000)
        service.sendBroadcast(Intent(Intent.ACTION_USER_PRESENT))
        advance(3_500)
        keyguard.setKeyguardLocked(false)

        // Reopening settings requests another start on the same service instance.
        controller.startCommand(0, 2)
        advance(0)
        openWindow(TARGET_APP)
        assertCatAfter(5_000)
    }

    @Test
    fun `starting the service again during active polling preserves elapsed time`() {
        preferences.setLimit(TARGET_APP.packageName, 5)
        openWindow(TARGET_APP)
        advance(2_000)
        controller.startCommand(0, 2)
        assertCatAfter(3_000)
    }

    @Test
    fun `starting the service while still locked keeps polling`() {
        preferences.setLimit(TARGET_APP.packageName, 5)
        val keyguard = shadowOf(service.getSystemService(KeyguardManager::class.java))
        keyguard.setKeyguardLocked(true)
        advance(1_000)
        service.sendBroadcast(Intent(Intent.ACTION_USER_PRESENT))
        advance(1_000)
        controller.startCommand(0, 2)
        keyguard.setKeyguardLocked(false)
        openWindow(TARGET_APP)
        assertCatAfter(5_000)
    }

    @Test
    fun `hour of uninterrupted playback shows six breaks`() {
        preferences.setLimit(TARGET_APP.packageName, 300)
        recordEvent(TARGET_APP, UsageEvents.Event.ACTIVITY_RESUMED)
        assertBreaksForHour(expectedFirst = 301_000)
    }

    @Test
    fun `hour with late keyguard release resumes without reopening settings`() {
        preferences.setLimit(TARGET_APP.packageName, 300)
        val keyguard = shadowOf(service.getSystemService(KeyguardManager::class.java))
        keyguard.setKeyguardLocked(true)
        advance(1_000)
        service.sendBroadcast(Intent(Intent.ACTION_USER_PRESENT))
        advance(3_100)
        keyguard.setKeyguardLocked(false)
        recordEvent(TARGET_APP, UsageEvents.Event.ACTIVITY_RESUMED)
        assertBreaksForHour()
    }

    @Test
    fun `hour with service restart during a video recovers the foreground app`() {
        preferences.setLimit(TARGET_APP.packageName, 300)
        recordEvent(TARGET_APP, UsageEvents.Event.ACTIVITY_RESUMED)
        advance(20_000)
        controller.destroy()
        controller = Robolectric.buildService(UsageMonitorService::class.java).create()
        service = controller.get()
        controller.startCommand(0, 1)
        assertBreaksForHour()
    }

    @Test
    fun `hour with a late resume after a video transition recovers the timer`() {
        preferences.setLimit(TARGET_APP.packageName, 300)
        recordEvent(TARGET_APP, UsageEvents.Event.ACTIVITY_RESUMED)
        advance(20_000)
        recordEvent(TARGET_APP, UsageEvents.Event.ACTIVITY_PAUSED)
        advance(1_100)
        recordEvent(TARGET_APP, UsageEvents.Event.ACTIVITY_RESUMED, age = 600)
        assertBreaksForHour()
    }

    @Test
    @Config(shadows = [FlakyUsageStats::class])
    fun `hour with one unavailable history query preserves elapsed time`() {
        preferences.setLimit(TARGET_APP.packageName, 300)
        recordEvent(TARGET_APP, UsageEvents.Event.ACTIVITY_RESUMED)
        advance(20_000)
        FlakyUsageStats.failNext = true
        advance(1_000)
        assertFalse(FlakyUsageStats.failNext)
        assertBreaksForHour(expectedFirst = 280_000)
    }

    @Test
    fun `wake without a new activity does not replay pre-lock usage`() {
        openWindow(TARGET_APP)
        advance(40_000)
        val power = shadowOf(service.getSystemService(PowerManager::class.java))
        power.turnScreenOn(false)
        advance(1_000)
        power.turnScreenOn(true)
        advance(70_000)
        assertTrue(overlays().isEmpty())
        openWindow(TARGET_APP)
        assertCatAfter(60_000)
    }

    @Test
    @Config(shadows = [FlakyUsageStats::class])
    fun `unavailable history hides the cat without ending its break`() {
        openWindow(TARGET_APP)
        assertCatAfter(60_000)
        FlakyUsageStats.failNext = true
        openWindow(OTHER_APP)
        assertTrue(overlays().isEmpty())
        advance(1_000)
        assertTrue(overlays().isEmpty())
        openWindow(TARGET_APP)
        assertEquals("あと 4:57", breakCountdown())
    }

    @Test
    fun `hour after dismissal without a home event starts another countdown`() {
        preferences.setLimit(TARGET_APP.packageName, 300)
        registerHome()
        openWindow(TARGET_APP)
        assertCatAfter(300_000)
        val button = overlays().single().findViewById<Button>(R.id.move_cat_button)
        // Start between polls so confirmation and the next poll have distinct timestamps.
        advance(250)
        touch(button, SystemClock.uptimeMillis(), MotionEvent.ACTION_DOWN)
        advance(10_000)
        assertTrue(overlays().isEmpty())
        // Allow one poll to resume tracking and one to observe the full five minutes.
        val first = assertBreaksForHour()
        assertTrue("first break at $first ms", first in 301_000L..302_000L)
    }

    private fun assertBreaksForHour(expectedFirst: Long? = null): Long {
        var count = 0
        var visible = false
        var first: Long? = null
        repeat(3_600) { second ->
            advance(1_000)
            val showing = overlays().isNotEmpty()
            if (showing && !visible) {
                count++
                if (first == null) first = (second + 1) * 1_000L
            }
            visible = showing
        }
        assertEquals("first break at $first ms", 6, count)
        if (expectedFirst != null) assertEquals(expectedFirst, first)
        return checkNotNull(first)
    }

    @Test
    fun `screen off stops polling and wake resumes it without another unlock broadcast`() {
        preferences.setLimit(TARGET_APP.packageName, 5)
        val keyguard = shadowOf(service.getSystemService(KeyguardManager::class.java))
        val power = shadowOf(service.getSystemService(PowerManager::class.java))
        keyguard.setKeyguardLocked(true)
        advance(1_000)
        service.sendBroadcast(Intent(Intent.ACTION_USER_PRESENT))
        advance(500)
        power.turnScreenOn(false)
        advance(8_000)
        assertTrue(overlays().isEmpty())
        power.turnScreenOn(true)
        advance(500)
        keyguard.setKeyguardLocked(false)
        openWindow(TARGET_APP)
        assertCatAfter(5_000)
    }

    @Test
    fun `turning off the screen cancels the pending overlay and resets the timer`() {
        openWindow(TARGET_APP)
        advance(50_000)
        val power = shadowOf(service.getSystemService(PowerManager::class.java))
        power.turnScreenOn(false)
        advance(1)
        assertTrue(overlays().isEmpty())

        power.turnScreenOn(true)
        advance(0)
        openWindow(TARGET_APP)
        assertCatAfter(60_000)
    }

    @Test
    fun `the cat leaves after five minutes and the timer starts over`() {
        openWindow(TARGET_APP)
        assertCatAfter(60_000)
        assertEquals("あと 5:00", breakCountdown())

        advance(299_500)
        assertEquals("あと 0:01", breakCountdown())
        advance(1_500)
        assertTrue(overlays().isEmpty())
        assertNull(shadowOf(service).nextStartedActivity)

        advance(58_000)
        assertTrue(overlays().isEmpty())
        advance(3_000)
        assertEquals(1, overlays().size)
    }

    @Test
    fun `a break continues on the home screen and only blocks its target app`() {
        registerHome()
        preferences.setLimit(OTHER_APP.packageName, 60)
        openWindow(TARGET_APP)
        assertCatAfter(60_000)

        openWindow(HOME_APP)
        advance(8_000)
        assertTrue(overlays().isEmpty())
        openWindow(OTHER_APP)
        advance(8_000)
        assertTrue(overlays().isEmpty())
        openWindow(TARGET_APP)
        assertEquals("あと 4:41", breakCountdown())
    }

    @Test
    fun `a break continues while the screen is off and can expire before wake`() {
        openWindow(TARGET_APP)
        assertCatAfter(60_000)
        val power = shadowOf(service.getSystemService(PowerManager::class.java))
        power.turnScreenOn(false)
        advance(30_000)
        assertTrue(overlays().isEmpty())

        power.turnScreenOn(true)
        advance(0)
        openWindow(TARGET_APP)
        assertEquals("あと 4:29", breakCountdown())

        power.turnScreenOn(false)
        advance(280_000)
        power.turnScreenOn(true)
        advance(0)
        openWindow(TARGET_APP)
        assertCatAfter(60_000)
    }

    @Test
    fun `disabling monitoring cancels the countdown and ignores later events`() {
        openWindow(TARGET_APP)
        advance(45_000)
        preferences.enabled = false
        advance(60_000)
        openWindow(TARGET_APP)
        advance(60_000)
        assertTrue(overlays().isEmpty())
    }

    @Test
    fun `an existing 30 second limit still works`() {
        preferences.setLimit(TARGET_APP.packageName, 30)
        openWindow(TARGET_APP)
        assertCatAfter(30_000)
    }

    @Test
    fun `saved limits of 5 and 10 seconds are updated to 3 seconds`() {
        preferences.setLimit(TARGET_APP.packageName, 10)
        preferences.setLimit(OTHER_APP.packageName, 30)
        assertEquals(3, PausePreferences(service).limitFor(TARGET_APP.packageName))
        assertEquals(30, preferences.limitFor(OTHER_APP.packageName))
        preferences.setLimit(TARGET_APP.packageName, 5)
        assertEquals(3, PausePreferences(service).limitFor(TARGET_APP.packageName))
    }

    @Test
    fun `opening the limit dialog selects the current minutes for replacement`() {
        preferences.setLimit(TARGET_APP.packageName, 30 * 60)
        withLimitDialog { dialog, field ->
            assertTrue(field.hasFocus())
            assertEquals(InputType.TYPE_CLASS_NUMBER, field.inputType and InputType.TYPE_MASK_CLASS)
            assertEquals("30", field.text.toString())
            assertEquals(0, field.selectionStart)
            assertEquals(field.length(), field.selectionEnd)
            assertEquals(
                WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_VISIBLE,
                checkNotNull(dialog.window).attributes.softInputMode and WindowManager.LayoutParams.SOFT_INPUT_MASK_STATE
            )
            field.text.replace(field.selectionStart, field.selectionEnd, "15")
            assertEquals("15", field.text.toString())
            dialog.cancel()
            assertEquals(30 * 60, preferences.limitFor(TARGET_APP.packageName))
        }
    }

    @Test
    fun `invalid input preserves the 3 second limit until corrected to one minute`() {
        preferences.setLimit(TARGET_APP.packageName, 3)
        withLimitDialog { dialog, field ->
            val save = dialog.getButton(AlertDialog.BUTTON_POSITIVE)
            assertEquals("", field.text.toString())

            for (input in listOf("", "0", "1441", "2147483648")) {
                field.setText(input)
                save.performClick()
                assertTrue("Dialog closed for '$input'", dialog.isShowing)
                assertEquals(service.getString(R.string.invalid_minutes), field.error?.toString())
                assertEquals(3, preferences.limitFor(TARGET_APP.packageName))
            }

            field.setText("1")
            save.performClick()
            assertFalse(dialog.isShowing)
            assertEquals(60, preferences.limitFor(TARGET_APP.packageName))
        }
    }

    @Test
    fun `replacing the selected minutes with 1440 saves a full day`() {
        withLimitDialog { dialog, field ->
            field.text.replace(field.selectionStart, field.selectionEnd, "1440")
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).performClick()
            assertFalse(dialog.isShowing)
            assertEquals(24 * 60 * 60, preferences.limitFor(TARGET_APP.packageName))
        }
    }

    @Test
    fun `a 3 second limit persists and shows the cat on the next poll`() {
        val settings = Robolectric.buildActivity(OfflineSettingsActivity::class.java).setup()
        try {
            val activity = settings.get()
            activity.findViewById<Button>(R.id.limit_button).performClick()
            ShadowAlertDialog.getLatestAlertDialog()
                .findViewById<Button>(R.id.debug_limit).performClick()
            assertEquals(3, PausePreferences(service).limitFor(TARGET_APP.packageName))
            assertTrue(activity.findViewById<Button>(R.id.limit_button).text.toString().endsWith("3秒"))
        } finally {
            settings.pause().stop().destroy()
        }

        openWindow(TARGET_APP)
        assertCatAfter(3_000)
    }

    @Test
    fun `a limit stored in minutes by an older version keeps its duration`() {
        preferences.removeTarget(TARGET_APP.packageName)
        preferences.storage.edit()
            .putString("target", TARGET_APP.packageName)
            .putInt("minutes", 2)
            .apply()
        PausePreferences(service)
        openWindow(TARGET_APP)
        assertCatAfter(120_000)
    }

    @Test
    fun `a removed 30 second limit stays removed after migration`() {
        preferences.removeTarget(TARGET_APP.packageName)
        preferences.storage.edit()
            .putString("target", TARGET_APP.packageName)
            .putInt("limit_seconds", 30)
            .apply()
        assertEquals(mapOf(TARGET_APP.packageName to 30), PausePreferences(service).appLimits)
        preferences.removeTarget(TARGET_APP.packageName)
        assertTrue(PausePreferences(service).appLimits.isEmpty())
    }

    @Test
    fun `only confirmed removal clears the saved limit and checkbox state`() {
        val app = TARGET_APP.packageName
        preferences.setTargetEnabled(app, false)
        val settings = Robolectric.buildActivity(OfflineSettingsActivity::class.java).setup()
        try {
            val activity = settings.get()
            activity.findViewById<Button>(R.id.limit_button).performClick()
            shadowOf(Looper.getMainLooper()).idle()
            val editor = ShadowAlertDialog.getLatestAlertDialog()
            val delete = editor.getButton(AlertDialog.BUTTON_NEUTRAL)
            assertEquals("削除", delete.text.toString())
            delete.performClick()
            assertTrue(ShadowAlertDialog.getLatestAlertDialog() !== editor)
            ShadowAlertDialog.getLatestAlertDialog().getButton(AlertDialog.BUTTON_NEGATIVE).performClick()
            shadowOf(Looper.getMainLooper()).idle()
            assertTrue(editor.isShowing)
            assertEquals(60, preferences.limitFor(app))
            assertFalse(preferences.isTargetEnabled(app))

            delete.performClick()
            ShadowAlertDialog.getLatestAlertDialog().getButton(AlertDialog.BUTTON_POSITIVE).performClick()
            shadowOf(Looper.getMainLooper()).idle()
            assertFalse(editor.isShowing)
            assertNull(activity.findViewById<View>(R.id.limit_button))
            assertNull(preferences.limitFor(app))
            preferences.setLimit(app, 120)
            assertEquals(mapOf(app to 120), preferences.activeLimits)
        } finally {
            settings.pause().stop().destroy()
        }
    }

    @Test
    fun `unchecking an app keeps its row and limit and checking it resumes monitoring`() {
        val settings = Robolectric.buildActivity(OfflineSettingsActivity::class.java).setup()
        try {
            val activity = settings.get()
            val checkbox = activity.findViewById<android.widget.CheckBox>(R.id.target_checkbox)
            assertTrue(checkbox.isChecked)
            checkbox.performClick()
            assertFalse(checkbox.isChecked)
            assertSame(checkbox, activity.findViewById<View>(R.id.target_checkbox))
            val saved = PausePreferences(service)
            assertEquals(60, saved.limitFor(TARGET_APP.packageName))
            assertTrue(saved.activeLimits.isEmpty())
            checkbox.performClick()
            assertEquals(mapOf(TARGET_APP.packageName to 60), saved.activeLimits)
        } finally {
            settings.pause().stop().destroy()
        }
    }

    @Test
    fun `unchecked apps do not trigger a break while other apps remain monitored`() {
        preferences.setLimit(OTHER_APP.packageName, 60)
        preferences.setTargetEnabled(TARGET_APP.packageName, false)
        openWindow(TARGET_APP)
        advance(65_000)
        assertTrue(overlays().isEmpty())
        openWindow(OTHER_APP)
        assertCatAfter(60_000)
    }

    @Test
    fun `selecting a filtered app adds it and preserves the first limit`() {
        val launcher = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val calendarApp = ComponentName("example.calendar", "example.calendar.MainActivity")
        val packages = shadowOf(service.packageManager)
        packages.addActivityIfNotPresent(calendarApp)
        val apps = listOf(TARGET_APP to "Configured", calendarApp to "Calendar", OTHER_APP to "Watch Target")
        for ((app, label) in apps) {
            val info = service.packageManager.getActivityInfo(app, 0)
            info.applicationInfo.nonLocalizedLabel = label
            packages.addResolveInfoForIntent(launcher, ResolveInfo().apply { activityInfo = info })
        }
        val settings = Robolectric.buildActivity(OfflineSettingsActivity::class.java).setup()
        try {
            settings.get().findViewById<Button>(R.id.target_button).performClick()
            val picker = ShadowAlertDialog.getLatestAlertDialog()
            val list = picker.findViewById<ListView>(R.id.app_picker_list)
            val search = picker.findViewById<EditText>(R.id.app_search)
            val empty = picker.findViewById<TextView>(R.id.app_search_empty)
            assertEquals(3, list.adapter.count)
            assertEquals("Calendar", list.adapter.getItem(0).toString())

            assertEquals("Configured", list.adapter.getItem(1).toString())
            assertFalse(list.adapter.isEnabled(1))
            val row = list.adapter.getView(1, null, list)
            assertEquals("追加済み", row.findViewById<TextView>(R.id.choice_status).text.toString())

            search.setText("configured")
            assertEquals(1, list.adapter.count)
            assertEquals("Configured", list.adapter.getItem(0).toString())
            assertEquals(View.GONE, empty.visibility)
            assertFalse(list.adapter.isEnabled(0))
            list.performItemClick(null, 0, list.adapter.getItemId(0))
            assertTrue(picker.isShowing)
            assertEquals(mapOf(TARGET_APP.packageName to 60), preferences.appLimits)

            search.setText("missing")
            assertEquals(0, list.adapter.count)
            assertEquals(View.VISIBLE, empty.visibility)
            search.setText("")
            assertEquals(3, list.adapter.count)
            assertEquals(View.GONE, empty.visibility)

            assertFalse(list.adapter.isEnabled(1))
            search.setText("  tArGeT ")
            val available = list.adapter.getView(0, row, list)
            assertTrue(available.isEnabled)
            assertEquals("＋", available.findViewById<TextView>(R.id.choice_status).text.toString())
            assertEquals(1, list.adapter.count)
            assertEquals("Watch Target", list.adapter.getItem(0).toString())
            list.performItemClick(null, 0, list.adapter.getItemId(0))
            shadowOf(Looper.getMainLooper()).idle()
            val limitDialog = ShadowAlertDialog.getLatestAlertDialog()
            assertEquals(View.GONE, limitDialog.getButton(AlertDialog.BUTTON_NEUTRAL).visibility)
            limitDialog.getButton(AlertDialog.BUTTON_POSITIVE).performClick()
            assertEquals(
                mapOf(TARGET_APP.packageName to 60, OTHER_APP.packageName to 300),
                preferences.appLimits
            )
        } finally {
            settings.pause().stop().destroy()
        }
    }

    @Test
    fun `cat switch defaults off and remembers the choice across settings visits`() {
        for (expected in listOf(false, true)) {
            val settings = Robolectric.buildActivity(OfflineSettingsActivity::class.java).setup()
            try {
                val cats = settings.get().findViewById<Switch>(R.id.cat_mode_switch)
                assertEquals(expected, cats.isChecked)
                cats.performClick()
                assertEquals(expected, PausePreferences(service).landscapeMode)
            } finally {
                settings.pause().stop().destroy()
            }
        }
    }

    @Test
    fun `landscape mode keeps one photo during a break and can return to cats`() {
        assertTrue(preferences.landscapeMode)
        openWindow(TARGET_APP)
        advance(60_000)
        val view = overlays().single()
        val photo = view.findViewById<ImageView>(R.id.break_landscape)
        val stage = view.findViewById<View>(R.id.cat_stage)
        val timer = view.findViewById<TextView>(R.id.break_countdown)
        assertTrue(timer.shadowRadius > 0f)
        val button = view.findViewById<Button>(R.id.move_cat_button)
        assertEquals(View.GONE, stage.visibility)
        assertEquals(View.VISIBLE, photo.visibility)
        assertEquals(service.getString(R.string.end_break), button.text.toString())
        assertEquals(View.VISIBLE, button.visibility)
        preferences.focusMode = true
        assertEquals(View.GONE, button.visibility)
        val first = checkNotNull(photo.drawable)
        advance(40_000)
        assertSame(first, photo.drawable)
        assertEquals(View.GONE, button.visibility)
        preferences.focusMode = false
        assertEquals(View.VISIBLE, button.visibility)
        preferences.landscapeMode = false
        advance(2_000)
        assertSame(view, overlays().single())
        assertEquals(View.VISIBLE, stage.visibility)
        assertEquals(0f, timer.shadowRadius, 0f)
        assertEquals(View.GONE, photo.visibility)
        assertEquals(service.getString(R.string.move_cat), button.text.toString())
    }

    @Test
    fun `focus mode prevents dismissal while the countdown continues`() {
        preferences.landscapeMode = false
        preferences.focusMode = true
        openWindow(TARGET_APP)
        advance(60_000)
        val button = overlays().single().findViewById<Button>(R.id.move_cat_button)
        assertFalse(button.isEnabled)
        assertEquals(View.GONE, button.visibility)
        val beforeHold = breakCountdown()
        val now = SystemClock.uptimeMillis()
        val down = MotionEvent.obtain(now, now, MotionEvent.ACTION_DOWN, 1f, 1f, 0)
        try {
            assertFalse(button.dispatchTouchEvent(down))
        } finally {
            down.recycle()
        }
        advance(10_000)
        assertNull(shadowOf(service).nextStartedActivity)
        val afterHold = breakCountdown()
        assertTrue(afterHold < beforeHold)

        preferences.focusMode = false
        assertTrue(button.isEnabled)
        assertEquals(View.VISIBLE, button.visibility)
        assertEquals(android.graphics.Color.WHITE, button.currentTextColor)
        assertEquals(afterHold, breakCountdown())
    }

    @Test
    fun `releasing the button before ten seconds keeps the cat in place`() {
        preferences.landscapeMode = false
        openWindow(TARGET_APP)
        advance(60_000)

        val button = overlays().single().findViewById<Button>(R.id.move_cat_button)
        assertEquals("退いてもらう", button.text.toString())
        assertFalse(button.isClickable)
        assertFalse(button.performClick())
        val pressedAt = SystemClock.uptimeMillis()
        touch(button, pressedAt, MotionEvent.ACTION_DOWN)
        advance(5_000)
        assertTrue(button.background.level in 4_900..5_000)
        assertEquals("退いてもらう", button.text.toString())
        advance(4_999)
        assertTrue(button.background.level > 9_900)
        touch(button, pressedAt, MotionEvent.ACTION_UP)
        assertEquals(0, button.background.level)
        advance(10_000)
        assertNull(shadowOf(service).nextStartedActivity)
        assertEquals(1, overlays().size)
    }

    @Test
    fun `holding the overlay button opens the home screen and resets the countdown`() {
        val home = registerHome()
        openWindow(TARGET_APP)
        assertCatAfter(60_000)

        val button = overlays().single().findViewById<Button>(R.id.move_cat_button)
        // Start between polls, as in the continuous usage test.
        advance(250)
        val pressedAt = SystemClock.uptimeMillis()
        touch(button, pressedAt, MotionEvent.ACTION_DOWN)
        advance(9_999)
        assertNull(shadowOf(service).nextStartedActivity)
        assertEquals(1, overlays().size)
        advance(1)
        val started = checkNotNull(shadowOf(service).nextStartedActivity)
        assertTrue(home.filterEquals(started))
        assertEquals(Intent.FLAG_ACTIVITY_NEW_TASK, started.flags)
        assertTrue(overlays().isEmpty())

        openWindow(HOME_APP)
        openWindow(TARGET_APP)
        assertCatAfter(60_000)
    }

    @Test
    fun `moving off the button cancels the hold`() {
        openWindow(TARGET_APP)
        advance(60_000)
        val button = overlays().single().findViewById<Button>(R.id.move_cat_button)
        val pressedAt = SystemClock.uptimeMillis()
        touch(button, pressedAt, MotionEvent.ACTION_DOWN)
        advance(4_000)
        touch(button, pressedAt, MotionEvent.ACTION_MOVE, x = -1f)
        assertEquals(0, button.background.level)
        advance(10_000)
        assertNull(shadowOf(service).nextStartedActivity)
        assertEquals(1, overlays().size)
    }

    @Test
    fun `leaving the overlay cancels a hold in progress`() {
        openWindow(TARGET_APP)
        advance(60_000)
        val button = overlays().single().findViewById<Button>(R.id.move_cat_button)
        touch(button, SystemClock.uptimeMillis(), MotionEvent.ACTION_DOWN)
        advance(3_000)
        openWindow(OTHER_APP)
        advance(10_000)
        assertNull(shadowOf(service).nextStartedActivity)
    }

    @Test
    fun `YouTube rules validate and persist without notification access`() {
        val youtube = app.catpause.domain.YOUTUBE
        preferences.removeTarget(TARGET_APP.packageName)
        shadowOf(service.packageManager).addActivityIfNotPresent(ComponentName(youtube, "Watch"))
        preferences.setLimit(youtube, 60)
        withLimitDialog { dialog, _ ->
            val toggle = dialog.findViewById<android.widget.Switch>(R.id.youtube_enabled)
            assertFalse(toggle.isChecked)
            toggle.performClick()
            assertEquals(View.VISIBLE, dialog.findViewById<Button>(R.id.youtube_access).visibility)
            val field = dialog.findViewById<EditText>(R.id.youtube_words)
            val save = dialog.getButton(AlertDialog.BUTTON_POSITIVE)
            field.setText("  ")
            save.performClick()
            assertTrue(dialog.isShowing)
            field.setText("Study With Me\nＳＴＵＤＹwithme")
            save.performClick()
            assertTrue(dialog.isShowing)
            field.setText("Study With Me\n勉強配信")
            save.performClick()
            assertFalse(dialog.isShowing)
        }
        val saved = PausePreferences(service).youtubeRule
        assertTrue(saved.enabled)
        assertEquals(listOf("Study With Me", "勉強配信"), saved.words)
        assertNull(service.playingYouTubeTitle())
        shadowOf(service.getSystemService(android.app.NotificationManager::class.java))
            .setNotificationListenerAccessGranted(
                ComponentName(service, app.catpause.infrastructure.PlaybackListener::class.java), true
            )
        withLimitDialog { dialog, _ ->
            assertEquals(View.GONE, dialog.findViewById<Button>(R.id.youtube_access).visibility)
            assertEquals(View.VISIBLE, dialog.findViewById<View>(R.id.youtube_options).visibility)
            dialog.dismiss()
        }
        preferences.removeTarget(youtube)
        assertFalse(preferences.youtubeRule.enabled)
        assertTrue(preferences.youtubeRule.words.isEmpty())
    }

    @Test
    fun `only active YouTube playback provides a title`() {
        shadowOf(service.getSystemService(android.app.NotificationManager::class.java))
            .setNotificationListenerAccessGranted(
                ComponentName(service, app.catpause.infrastructure.PlaybackListener::class.java), true
            )
        val session = MediaSession(service, "test")
        try {
            val controller = session.controller
            val media = shadowOf(controller)
            shadowOf(service.getSystemService(MediaSessionManager::class.java)).addController(controller)
            media.setPlaybackState(PlaybackState.Builder().setState(PlaybackState.STATE_PLAYING, 0, 1f).build())
            media.setMetadata(MediaMetadata.Builder().putString(MediaMetadata.METADATA_KEY_TITLE, "Study").build())
            assertNull(service.playingYouTubeTitle())
            media.setPackageName(app.catpause.domain.YOUTUBE)
            assertEquals("Study", service.playingYouTubeTitle())
            media.setMetadata(MediaMetadata.Builder().build())
            assertNull(service.playingYouTubeTitle())
            media.setMetadata(MediaMetadata.Builder().putString(MediaMetadata.METADATA_KEY_DISPLAY_TITLE, "Live").build())
            assertEquals("Live", service.playingYouTubeTitle())
            media.setPlaybackState(PlaybackState.Builder().setState(PlaybackState.STATE_PAUSED, 0, 0f).build())
            assertNull(service.playingYouTubeTitle())
        } finally {
            session.release()
        }
    }

    private fun withLimitDialog(check: (AlertDialog, EditText) -> Unit) {
        val settings = Robolectric.buildActivity(OfflineSettingsActivity::class.java).setup()
        try {
            settings.get().findViewById<Button>(R.id.limit_button).performClick()
            shadowOf(Looper.getMainLooper()).idle()
            val dialog = ShadowAlertDialog.getLatestAlertDialog()
            val field = dialog.findViewById<EditText>(R.id.limit_minutes)
            check(dialog, field)
        } finally {
            settings.pause().stop().destroy()
        }
    }

    private fun touch(button: Button, pressedAt: Long, action: Int, x: Float = 1f) {
        val event = MotionEvent.obtain(pressedAt, SystemClock.uptimeMillis(), action, x, 1f, 0)
        try {
            assertTrue(button.dispatchTouchEvent(event))
        } finally {
            event.recycle()
        }
    }

    private fun usageAccess(mode: Int) {
        val ops = shadowOf(service.getSystemService(AppOpsManager::class.java))
        ops.setMode(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), service.packageName, mode)
    }

    private fun registerHome(): Intent {
        val home = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        val packages = shadowOf(service.packageManager)
        packages.addActivityIfNotPresent(HOME_APP)
        packages.addResolveInfoForIntent(home, ResolveInfo().apply {
            activityInfo = service.packageManager.getActivityInfo(HOME_APP, 0)
            isDefault = true
        })
        return home
    }

    private fun openWindow(component: ComponentName) {
        recordEvent(component, UsageEvents.Event.ACTIVITY_RESUMED)
        advance(1_000)
    }

    private fun recordEvent(component: ComponentName, type: Int, age: Long = 0) {
        // Instrumented app code uses Robolectric's uptime as its wall clock.
        val event = EventBuilder.buildEvent()
            .setPackage(component.packageName)
            .setClass(component.className)
            .setTimeStamp(SystemClock.uptimeMillis() - age)
            .setEventType(type)
            .build()
        shadowOf(service.getSystemService(UsageStatsManager::class.java)).addEvent(event)
    }

    private fun assertCatAfter(milliseconds: Long) {
        advance(milliseconds - 1_000)
        assertTrue(overlays().isEmpty())
        advance(1_000)
        assertEquals(1, overlays().size)
    }

    private fun advance(milliseconds: Long) {
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(milliseconds))
    }

    private fun breakCountdown(): String =
        overlays().single().findViewById<TextView>(R.id.break_countdown).text.toString()

    private fun overlays(): List<View> {
        val windows = service.getSystemService(WindowManager::class.java)
        val manager = Shadow.extract<ShadowWindowManagerImpl>(windows)
        return manager.views.filter {
            (it.layoutParams as? WindowManager.LayoutParams)?.type ==
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        }
    }

    private companion object {
        val TARGET_APP = ComponentName("example.target", "example.target.MainActivity")
        val OTHER_APP = ComponentName("example.other", "example.other.MainActivity")
        val HOME_APP = ComponentName("example.launcher", "example.launcher.HomeActivity")
    }
}

class OfflineSettingsActivity : MainActivity() {
    internal override fun createUpdateSource(): AppUpdateSource = object : AppUpdateSource {
        override fun latest(): AppRelease? = null

        override fun download(release: AppRelease): java.io.File = error("No update is available")
    }
}

@Implements(UsageStatsManager::class)
class FlakyUsageStats : ShadowUsageStatsManager() {
    companion object {
        var failNext = false
    }

    @Implementation
    override fun queryEvents(beginTime: Long, endTime: Long): UsageEvents? {
        if (failNext) {
            failNext = false
            return null
        }
        return super.queryEvents(beginTime, endTime)
    }
}
