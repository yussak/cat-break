package app.catpause.e2e

import android.graphics.Bitmap
import android.graphics.Color
import app.catpause.R
import kotlin.math.abs
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.BySelector
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.UiObject2
import androidx.test.uiautomator.Until
import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class CatBreakTest {
    private val device = UiDevice.getInstance(InstrumentationRegistry.getInstrumentation())
    private val catButton = By.res(APP, "move_cat_button")

    @Before
    fun configureTenSecondLimit() {
        device.executeShellCommand("cmd appops set $APP GET_USAGE_STATS allow")
        device.executeShellCommand("cmd appops set $APP SYSTEM_ALERT_WINDOW allow")
        device.executeShellCommand("am start -W -n $APP/.MainActivity")
        val addApp = By.res(APP, "target_button")
        requireObject(addApp)
        device.findObject(By.desc("${TARGET_LABEL}を対象から外す"))?.click()
        requireObject(addApp).click()
        val search = requireObject(By.res(APP, "app_search"))
        search.click()
        search.text = "e2e target"
        requireObject(By.text(TARGET_LABEL)).click()
        requireObject(By.res(APP, "ten_second_limit")).click()
        requireObject(By.text("$TARGET_LABEL · 10秒"))
        requireObject(By.text("監視中"))
    }

    @After
    fun returnToLauncher() {
        device.pressHome()
    }

    @Test
    fun searchingForAnAddedAppShowsItsStatusAndKeepsTheLimit() {
        requireObject(By.res(APP, "target_button")).click()
        val added = By.res(APP, "choice_status").text("追加済み")
        requireObject(added).click()
        device.waitForIdle()
        requireObject(By.text(TARGET_LABEL))
        val search = requireObject(By.res(APP, "app_search"))
        search.click()
        search.text = "e2e target"
        requireObject(added).click()
        device.waitForIdle()
        requireObject(added)
        assertFalse(device.hasObject(By.res(APP, "ten_second_limit")))
        search.text = "no-such-app-123"
        requireObject(By.res(APP, "app_search_empty"))
        requireObject(By.res(APP, "app_search")).text = "E2E TARGET"
        requireObject(added)
        requireObject(By.res("android", "button2")).click()
        requireObject(By.text("$TARGET_LABEL · 10秒"))
    }

    @Test
    fun catAppearsAtTheLimitAndTheFullHoldReturnsToHome() {
        openTarget(freshTask = true)
        counter(0).click()
        counter(1)
        assertCatStaysHidden(5_000)
        requireObject(catButton, 12_000)
        assertStatusBarBackground()
        val countdown = By.res(APP, "break_countdown")
        val initialTime = requireObject(countdown).text
        assertTrue(initialTime.matches(Regex("あと [0-5]:[0-5][0-9]")))

        holdCat(4_000)
        requireObject(catButton)
        assertNotEquals(initialTime, requireObject(countdown).text)
        holdCat(5_500)
        assertTrue("The cat should disappear after the full hold", device.wait(Until.gone(catButton), UI_TIMEOUT))
        requireObject(By.pkg(device.launcherPackageName))

        openTarget()
        assertCatStaysHidden(6_000)
        requireObject(catButton, 12_000)
    }

    @Test
    fun returningFromHomeResumesTheCountdown() {
        openTarget(freshTask = true)
        counter(0)
        assertCatStaysHidden(7_000)

        assertTrue(device.pressHome())
        requireObject(By.pkg(device.launcherPackageName))
        assertCatStaysHidden(6_000)
        openTarget()
        assertCatStaysHidden(1_000)
        requireObject(catButton, 6_000)
    }

    private fun assertStatusBarBackground() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val expected = instrumentation.targetContext.getColor(R.color.overlay_status_bar)
        device.waitForIdle()
        val screenshot = checkNotNull(instrumentation.uiAutomation.takeScreenshot())
        val bitmap = checkNotNull(screenshot.copy(Bitmap.Config.ARGB_8888, false))
        screenshot.recycle()
        try {
            // Sample between the clock and system icons on the portrait emulator.
            val y = (12 * instrumentation.targetContext.resources.displayMetrics.density).toInt()
            val samples = (30..70).map { bitmap.getPixel(bitmap.width * it / 100, y) }
            val matches = samples.count {
                abs(Color.red(it) - Color.red(expected)) <= 5 &&
                    abs(Color.green(it) - Color.green(expected)) <= 5 &&
                    abs(Color.blue(it) - Color.blue(expected)) <= 5
            }
            assertTrue("Status bar at y=$y matched in $matches of ${samples.size} samples, center=${samples[20].toUInt().toString(16)}",
                matches > samples.size / 2)
        } finally {
            bitmap.recycle()
        }
    }

    private fun openTarget(freshTask: Boolean = false) {
        val flags = if (freshTask) "0x10008000" else "0x10000000"
        val start = device.executeShellCommand("am start -W -f $flags -n $TARGET_PACKAGE/app.catpause.e2e.TargetActivity 2>&1")
        assertTrue("Could not open the test app: $start", start.contains("Status: ok"))
        requireObject(By.pkg(TARGET_PACKAGE).textStartsWith("Test count: "))
    }

    private fun counter(value: Int): UiObject2 =
        requireObject(By.pkg(TARGET_PACKAGE).text("Test count: $value"))

    private fun holdCat(milliseconds: Int) {
        val center = requireObject(catButton).visibleCenter
        device.executeShellCommand("input swipe ${center.x} ${center.y} ${center.x} ${center.y} $milliseconds")
    }

    private fun assertCatStaysHidden(milliseconds: Long) {
        assertFalse("The cat appeared too early", device.wait(Until.hasObject(catButton), milliseconds))
    }

    private fun requireObject(selector: BySelector, timeout: Long = UI_TIMEOUT): UiObject2 {
        val found = device.wait(Until.findObject(selector), timeout)
        assertNotNull("Expected $selector within ${timeout}ms", found)
        return checkNotNull(found)
    }

    private companion object {
        const val APP = "app.catpause"
        const val TARGET_PACKAGE = "app.catpause.e2e.target"
        const val TARGET_LABEL = "Cat Break E2E Target"
        const val UI_TIMEOUT = 8_000L
    }
}
