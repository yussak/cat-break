package app.catpause

import android.app.Activity
import android.content.Intent
import android.content.pm.PackageInstaller
import android.provider.Settings
import android.view.View
import android.widget.Button
import com.google.common.util.concurrent.MoreExecutors
import java.io.File
import java.net.URI
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
    fun downloadsOnOpenAndSubmitsTheUpdateWhenTheUserGrantsInstallPermission() {
        withUpdate(permissionGranted = false) { activity, card, installer, source ->
            card.onResume()
            val button = activity.findViewById<Button>(R.id.update_button)
            assertEquals(1, source.downloads)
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
    fun automaticallyInstallsAndOpensSystemConfirmationOnceWhenRequired() {
        withUpdate(permissionGranted = true) { activity, card, installer, source ->
            card.onResume()
            assertEquals(1, source.downloads)
            val install = installer.state as UpdateInstaller.State.Installing
            assertEquals(View.GONE, activity.findViewById<Button>(R.id.update_button).visibility)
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
            val button = activity.findViewById<Button>(R.id.update_button)
            assertEquals(View.VISIBLE, button.visibility)
            assertEquals(activity.getString(R.string.update_retry), button.text.toString())
            assertFalse(installer.shouldInstallAutomatically(RELEASE.versionCode))
            assertEquals(1, source.downloads)
        }
    }

    @Test
    fun ignoresResultsForADifferentSession() {
        withUpdate(permissionGranted = true) { _, card, installer, _ ->
            card.onResume()
            val install = installer.state as UpdateInstaller.State.Installing
            installer.onResult(result(install.sessionId + 1, PackageInstaller.STATUS_FAILURE))
            assertEquals(install, installer.state)
        }
    }

    private fun withUpdate(
        permissionGranted: Boolean,
        test: (Activity, UpdateCard, UpdateInstaller, TestUpdateSource) -> Unit
    ) {
        val controller = Robolectric.buildActivity(Activity::class.java).setup()
        val activity = controller.get()
        activity.setContentView(R.layout.settings)
        val apk = File(activity.cacheDir, "cat-break-test.apk").apply { writeText("test APK") }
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

    private class TestUpdateSource(private val apk: File) : AppUpdateSource {
        var downloads = 0
            private set

        override fun latest() = RELEASE

        override fun download(release: AppRelease): File {
            downloads++
            return apk
        }
    }

    private companion object {
        val RELEASE = AppRelease(16, "cat break 0.1.15", URI("https://github.com"), 8, "")
    }
}
