package app.catpause.e2e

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
    fun configureDebugLimit() {
        device.executeShellCommand("cmd appops set $APP GET_USAGE_STATS allow")
        device.executeShellCommand("cmd appops set $APP SYSTEM_ALERT_WINDOW allow")
        device.executeShellCommand("am start -W -n $APP/.MainActivity")
        val addApp = By.res(APP, "target_button")
        requireObject(addApp)
        val target = By.desc("${TARGET_LABEL}を監視する")
        val existing = device.findObject(target)
        if (existing == null) {
            requireObject(addApp).click()
            val search = requireObject(By.res(APP, "app_search"))
            search.click()
            search.text = "e2e target"
            requireObject(By.text(TARGET_LABEL)).click()
            requireObject(By.res(APP, "debug_limit")).click()
        } else {
            if (existing.isChecked) {
                existing.click()
                requireObject(By.desc("${TARGET_LABEL}を監視する").checked(false))
            }
            requireObject(target).click()
        }
        requireObject(By.text("$TARGET_LABEL · 5秒"))
        requireObject(By.text("監視中"))
    }

    @After
    fun returnToLauncher() {
        device.pressHome()
    }

    // API 29 requires DEX method names without spaces.
    @Test
    @JvmName("searchingForAnAddedAppShowsItsStatusAndKeepsTheLimit")
    fun `searching for an added app shows its status and preserves its limit`() {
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
        assertFalse(device.hasObject(By.res(APP, "debug_limit")))
        search.text = "no-such-app-123"
        requireObject(By.res(APP, "app_search_empty"))
        requireObject(By.res(APP, "app_search")).text = "E2E TARGET"
        requireObject(added)
        requireObject(By.res("android", "button2")).click()
        requireObject(By.text("$TARGET_LABEL · 5秒"))
    }

    @Test
    @JvmName("catAppearsAtTheLimitAndTheFullHoldReturnsToHome")
    fun `the cat appears at the limit and a full hold returns to the home screen`() {
        openTarget(freshTask = true)
        counter(0).click()
        counter(1)
        assertCatStaysHidden(1_500)
        requireObject(catButton, 7_000)
        val countdown = By.res(APP, "break_countdown")
        val initialTime = requireObject(countdown).text
        assertTrue(initialTime.matches(Regex("あと [0-5]:[0-5][0-9]")))

        holdCat(4_000)
        requireObject(catButton)
        assertNotEquals(initialTime, requireObject(countdown).text)
        val inst = InstrumentationRegistry.getInstrumentation()
        val dir = inst.targetContext.filesDir
        device.executeShellCommand("settings put global animator_duration_scale 10")
        Thread.sleep(700)
        val center = requireObject(catButton).visibleCenter
        val hold = Thread {
            device.executeShellCommand("input swipe ${center.x} ${center.y} ${center.x} ${center.y} 5500")
        }
        hold.start()
        Thread.sleep(2800)
        val start = android.os.SystemClock.elapsedRealtime()
        for (i in 0..23) {
            val elapsed = android.os.SystemClock.elapsedRealtime() - start
            if (elapsed > 5300) break
            val shot = inst.uiAutomation.takeScreenshot() ?: continue
            java.io.File(dir, "frame-$elapsed.png").outputStream().use {
                shot.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it)
            }
            shot.recycle()
            Thread.sleep(100)
        }
        hold.join()
        device.executeShellCommand("settings put global animator_duration_scale 1")
        assertTrue("The cat should disappear after the full hold", device.wait(Until.gone(catButton), UI_TIMEOUT))
        requireObject(By.pkg(device.launcherPackageName))

        openTarget()
        assertCatStaysHidden(2_000)
        requireObject(catButton, 7_000)
    }

    @Test
    @JvmName("returningFromHomeResumesTheCountdown")
    fun `returning from the home screen resumes the countdown`() {
        openTarget(freshTask = true)
        counter(0)
        assertCatStaysHidden(2_500)

        assertTrue(device.pressHome())
        requireObject(By.pkg(device.launcherPackageName))
        assertCatStaysHidden(6_000)
        openTarget()
        requireObject(catButton, 4_000)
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
