package app.catpause

import android.app.Activity
import android.content.Intent
import android.provider.Settings
import android.view.View
import android.widget.Button
import com.google.common.util.concurrent.MoreExecutors
import java.io.File
import java.net.URI
import org.junit.Assert.assertEquals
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
    fun takesTheUserFromUpdateAvailableThroughPermissionToAndroidInstaller() {
        val controller = Robolectric.buildActivity(Activity::class.java).setup()
        val activity = controller.get()
        activity.setContentView(R.layout.settings)
        val apk = File(activity.cacheDir, "app-updates/cat-break-7.apk")
        apk.parentFile!!.mkdirs()
        apk.writeText("test APK")
        val source = object : AppUpdateSource {
            override fun latest() = AppRelease(7, "cat break 0.1.6", URI("https://github.com"), 8, "")

            override fun download(release: AppRelease): File = apk
        }
        val card = UpdateCard(activity, source, MoreExecutors.newDirectExecutorService())
        val packages = shadowOf(activity.packageManager)
        try {
            packages.setCanRequestPackageInstalls(false)
            card.onResume()
            assertEquals(View.VISIBLE, activity.findViewById<View>(R.id.update_panel).visibility)
            val update = activity.findViewById<Button>(R.id.update_button)
            assertEquals("更新する", update.text.toString())
            update.performClick()

            val settings = shadowOf(activity).nextStartedActivity
            assertEquals(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, settings.action)
            assertEquals("package:${activity.packageName}", settings.dataString)

            card.onPause()
            packages.setCanRequestPackageInstalls(true)
            card.onResume()
            val installer = shadowOf(activity).nextStartedActivity
            assertEquals(Intent.ACTION_VIEW, installer.action)
            assertEquals("application/vnd.android.package-archive", installer.type)
            assertEquals("${activity.packageName}.updates", installer.data?.authority)
            assertTrue(installer.flags and Intent.FLAG_GRANT_READ_URI_PERMISSION != 0)
        } finally {
            packages.setCanRequestPackageInstalls(false)
            card.close()
            controller.pause().stop().destroy()
        }
    }
}
