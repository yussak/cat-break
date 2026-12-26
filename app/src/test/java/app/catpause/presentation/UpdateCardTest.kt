package app.catpause.presentation

import android.app.Activity
import android.content.Intent
import android.content.pm.PackageInstaller
import android.os.Looper
import android.provider.Settings
import android.view.View
import android.widget.Button
import app.catpause.R
import app.catpause.application.AppRelease
import app.catpause.application.AppUpdateSource
import app.catpause.infrastructure.UpdateInstaller
import com.google.common.util.concurrent.MoreExecutors
import java.io.File
import java.net.URI
import java.time.Duration
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
@GraphicsMode(GraphicsMode.Mode.LEGACY)
class UpdateCardTest {
    @Test
    fun `offers without downloading a release published while the app stays open`() {
        withUpdate(permissionGranted = true) { activity, card, installer, source ->
            source.currentRelease = null
            card.onResume()
            val button = activity.findViewById<Button>(R.id.update_button)
            val panel = activity.findViewById<View>(R.id.update_panel)
            assertEquals(1, source.checks)
            assertEquals(View.GONE, panel.visibility)

            source.currentRelease = RELEASE
            advance(59_999)
            assertEquals(View.GONE, panel.visibility)
            advance(1)
            assertEquals(2, source.checks)
            assertEquals(0, source.downloads)
            assertEquals(View.VISIBLE, panel.visibility)
            assertEquals(activity.getString(R.string.update_apply), button.text.toString())
            assertEquals(UpdateInstaller.State.Idle, installer.state)

            advance(60_000)
            assertEquals(3, source.checks)
            assertEquals(0, source.downloads)
            assertTrue(activity.packageManager.packageInstaller.mySessions.isEmpty())
            button.performClick()
            assertTrue(installer.state is UpdateInstaller.State.Installing)
            assertEquals(1, source.downloads)
        }
    }

    @Test
    fun `pauses update checks in the background and checks again on return`() {
        withUpdate(permissionGranted = true) { activity, card, installer, source ->
            source.currentRelease = null
            card.onResume()
            card.onPause()
            source.currentRelease = RELEASE
            advance(120_000)
            assertEquals(1, source.checks)
            assertEquals(0, source.downloads)

            card.onResume()
            assertEquals(2, source.checks)
            assertEquals(0, source.downloads)
            assertEquals(UpdateInstaller.State.Idle, installer.state)
            assertEquals(activity.getString(R.string.update_apply),
                activity.findViewById<Button>(R.id.update_button).text.toString())
        }
    }

    @Test
    fun `requests install permission only after the user taps update`() {
        withUpdate(permissionGranted = false) { activity, card, installer, source ->
            card.onResume()
            val button = activity.findViewById<Button>(R.id.update_button)
            assertEquals(0, source.downloads)
            assertEquals(activity.getString(R.string.update_apply), button.text.toString())
            assertEquals(UpdateInstaller.State.Idle, installer.state)
            assertNull(shadowOf(activity).nextStartedActivity)

            button.performClick()
            assertEquals(activity.getString(R.string.update_allow_installation), button.text.toString())
            assertNull(shadowOf(activity).nextStartedActivity)

            button.performClick()
            val settings = shadowOf(activity).nextStartedActivity
            assertEquals(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, settings.action)
            assertEquals("package:${activity.packageName}", settings.dataString)

            card.onPause()
            shadowOf(activity.packageManager).setCanRequestPackageInstalls(true)
            card.onResume()
            assertEquals(1, source.downloads)
            assertTrue(installer.state is UpdateInstaller.State.Installing)
            assertEquals(
                activity.packageName,
                activity.packageManager.packageInstaller.mySessions.single().appPackageName
            )
            assertNull(shadowOf(activity).nextStartedActivity)
        }
    }

    @Test
    fun `opens system confirmation once when required after the user taps update`() {
        withUpdate(permissionGranted = true) { activity, card, installer, source ->
            card.onResume()
            assertEquals(0, source.downloads)
            assertEquals(UpdateInstaller.State.Idle, installer.state)
            val button = activity.findViewById<Button>(R.id.update_button)
            button.performClick()
            val install = installer.state as UpdateInstaller.State.Installing
            assertEquals(View.GONE, button.visibility)
            assertNull(shadowOf(activity).nextStartedActivity)

            card.onPause()
            installer.onResult(
                result(install.sessionId, PackageInstaller.STATUS_PENDING_USER_ACTION)
                    .putExtra(Intent.EXTRA_INTENT, Intent("app.catpause.test.CONFIRM_UPDATE"))
            )
            assertNull(shadowOf(activity).nextStartedActivity)

            card.onResume()
            assertEquals("app.catpause.test.CONFIRM_UPDATE", shadowOf(activity).nextStartedActivity.action)
            card.onPause()
            card.onResume()
            assertNull(shadowOf(activity).nextStartedActivity)

            installer.onResult(result(install.sessionId, PackageInstaller.STATUS_FAILURE_ABORTED))
            assertEquals(View.VISIBLE, button.visibility)
            assertEquals(activity.getString(R.string.update_retry), button.text.toString())
            assertEquals(1, source.downloads)
        }
    }

    @Test
    fun `installs on return if download finishes while paused`() {
        withUpdate(permissionGranted = true) { activity, card, installer, source ->
            card.onResume()
            source.duringDownload = card::onPause
            activity.findViewById<Button>(R.id.update_button).performClick()
            assertEquals(UpdateInstaller.State.Idle, installer.state)

            card.onResume()
            assertTrue(installer.state is UpdateInstaller.State.Installing)
            assertEquals(1, source.downloads)
        }
    }

    @Test
    fun `missing cached apk after granting permission requires a new tap`() {
        withUpdate(permissionGranted = false) { activity, card, installer, source ->
            card.onResume()
            val button = activity.findViewById<Button>(R.id.update_button)
            button.performClick()
            button.performClick()
            card.onPause()
            assertTrue(source.apk.delete())
            shadowOf(activity.packageManager).setCanRequestPackageInstalls(true)

            card.onResume()
            assertEquals(1, source.downloads)
            assertEquals(UpdateInstaller.State.Idle, installer.state)
            assertEquals(activity.getString(R.string.update_apply), button.text.toString())
        }
    }

    @Test
    fun `failed download waits for another tap even after a periodic check`() {
        withUpdate(permissionGranted = true) { activity, card, installer, source ->
            card.onResume()
            source.duringDownload = { error("offline") }
            val button = activity.findViewById<Button>(R.id.update_button)
            button.performClick()
            assertEquals(activity.getString(R.string.update_retry), button.text.toString())
            source.duringDownload = {}
            advance(60_000)
            assertEquals(1, source.downloads)
            assertEquals(UpdateInstaller.State.Idle, installer.state)
            button.performClick()
            assertEquals(2, source.downloads)
            assertTrue(installer.state is UpdateInstaller.State.Installing)
        }
    }

    @Test
    fun `ignores results for a different session`() {
        withUpdate(permissionGranted = true) { activity, card, installer, _ ->
            card.onResume()
            activity.findViewById<Button>(R.id.update_button).performClick()
            val install = installer.state as UpdateInstaller.State.Installing
            installer.onResult(result(install.sessionId + 1, PackageInstaller.STATUS_FAILURE))
            assertEquals(install, installer.state)
        }
    }

    private fun advance(milliseconds: Long) {
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(milliseconds))
    }

    private fun withUpdate(
        permissionGranted: Boolean,
        test: (Activity, UpdateCard, UpdateInstaller, TestUpdateSource) -> Unit
    ) {
        val controller = Robolectric.buildActivity(Activity::class.java).setup()
        val activity = controller.get()
        activity.setContentView(R.layout.settings)
        val apk = File(activity.cacheDir, "scene-break-test.apk").apply { writeText("test APK") }
        val source = TestUpdateSource(apk)
        val installer = UpdateInstaller(activity, MoreExecutors.directExecutor())
        val card = UpdateCard(activity, source, MoreExecutors.newDirectExecutorService(), installer)
        val packages = shadowOf(activity.packageManager)
        try {
            packages.setCanRequestPackageInstalls(permissionGranted)
            test(activity, card, installer, source)
        } finally {
            packages.setCanRequestPackageInstalls(false)
            card.close()
            controller.pause().stop().destroy()
        }
    }

    private fun result(sessionId: Int, status: Int) = Intent(UpdateInstaller.RESULT_ACTION)
        .putExtra(PackageInstaller.EXTRA_SESSION_ID, sessionId)
        .putExtra(PackageInstaller.EXTRA_STATUS, status)

    private class TestUpdateSource(val apk: File) : AppUpdateSource {
        var currentRelease: AppRelease? = RELEASE
        var duringDownload: () -> Unit = {}
        var checks = 0
            private set
        var downloads = 0
            private set

        override fun latest(): AppRelease? {
            checks++
            return currentRelease
        }

        override fun download(release: AppRelease): File {
            downloads++
            duringDownload()
            return apk
        }
    }

    private companion object {
        val RELEASE = AppRelease(16, "scene break 0.1.15", URI("https://github.com"), 8, "")
    }
}
