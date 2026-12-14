package app.catpause.e2e

import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.BySelector
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.UiObject2
import androidx.test.uiautomator.Until
import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class CatBreakTest {
    private val device = UiDevice.getInstance(InstrumentationRegistry.getInstrumentation())
    private val catButton = By.res(APP, "move_cat_button")

    @Before
    fun configureThirtySecondLimit() {
        device.executeShellCommand("cmd appops set $APP GET_USAGE_STATS allow")
        device.executeShellCommand("cmd appops set $APP SYSTEM_ALERT_WINDOW allow")
        device.executeShellCommand("am start -W -n $APP/.MainActivity")
        val addApp = requireObject(By.res(APP, "target_button"))
        val existingLimit = device.findObject(By.textStartsWith("$TARGET_LABEL ·"))
        if (existingLimit == null) {
            addApp.click()
            requireObject(By.text(TARGET_LABEL)).click()
        } else {
            existingLimit.click()
        }
        requireObject(By.res("android", "button3")).click()
        requireObject(By.text("$TARGET_LABEL · 30秒"))
        requireObject(By.text("監視中"))
    }

    @After
    fun returnToLauncher() {
        device.pressHome()
    }

    @Test
    fun catAppearsAtTheLimitAndDismissalKeepsTheSameAppOpen() {
        openTarget(freshTask = true)
        counter(0).click()
        counter(1)
        assertCatStaysHidden(25_000)
        requireObject(catButton, 12_000)

        holdCat(4_000)
        requireObject(catButton)
        holdCat(5_500)
        assertTrue("The cat should disappear after the full hold", device.wait(Until.gone(catButton), UI_TIMEOUT))

        counter(1).click()
        counter(2)
        assertCatStaysHidden(4_000)
    }

    @Test
    fun leavingTheAppResetsItsCountdown() {
        openTarget(freshTask = true)
        counter(0)
        assertCatStaysHidden(20_000)

        assertTrue(device.pressHome())
        requireObject(By.pkg(device.launcherPackageName))
        openTarget()
        assertCatStaysHidden(25_000)
        requireObject(catButton, 12_000)
    }

    private fun openTarget(freshTask: Boolean = false) {
        val component = "$TARGET_PACKAGE/${TargetActivity::class.java.name}"
        val flags = if (freshTask) "--activity-new-task --activity-clear-task" else ""
        val start = device.executeShellCommand("am start -W $flags -n $component")
        assertTrue(start, start.contains("Status: ok"))
        requireObject(By.pkg(TARGET_PACKAGE).textStartsWith("Test count: "))
    }

    private fun counter(value: Int): UiObject2 =
        requireObject(By.pkg(TARGET_PACKAGE).text(TargetActivity.counterText(value)))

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
        const val TARGET_PACKAGE = "app.catpause.test"
        const val TARGET_LABEL = "Cat Break E2E Target"
        const val UI_TIMEOUT = 8_000L
    }
}
