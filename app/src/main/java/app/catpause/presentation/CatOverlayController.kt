package app.catpause.presentation

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.graphics.PixelFormat
import android.hardware.display.DisplayManager
import android.os.Build
import android.util.Log
import android.view.ContextThemeWrapper
import android.view.Display
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.WindowInsets
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.TextView
import android.widget.Toast
import app.catpause.HoldButton
import app.catpause.R
import app.catpause.application.BreakOverlay

internal class CatOverlayController(private val context: Context) : BreakOverlay {
    private val overlayContext by lazy { createOverlayContext() }
    private val windows by lazy { overlayContext.getSystemService(WindowManager::class.java) }
    private var overlay: View? = null

    private fun createOverlayContext(): Context {
        if (Build.VERSION.SDK_INT < 30) return context
        val display = context.getSystemService(DisplayManager::class.java).getDisplay(Display.DEFAULT_DISPLAY)
            ?: return context
        return context.createDisplayContext(display)
            .createWindowContext(WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY, null)
    }

    override fun show(remainingMillis: Long, onConfirmed: () -> Unit) {
        overlay?.let { view ->
            updateBreakCountdown(view, remainingMillis)
            return
        }
        val theme = ContextThemeWrapper(overlayContext, R.style.Theme_CatPause)
        val view = FrameLayout(theme).apply {
            // The foreground app controls whether status icons are light or dark.
            setBackgroundResource(R.color.overlay_status_bar)
            LayoutInflater.from(theme).inflate(R.layout.pause_overlay, this)
            setOnApplyWindowInsetsListener { root, insets ->
                val safe = if (Build.VERSION.SDK_INT >= 30) {
                    insets.getInsets(WindowInsets.Type.statusBars() or WindowInsets.Type.displayCutout())
                } else {
                    @Suppress("DEPRECATION")
                    insets.systemWindowInsets
                }
                root.setPadding(safe.left, safe.top, safe.right, safe.bottom)
                insets
            }
        }
        view.accessibilityPaneTitle = context.getString(R.string.app_name)
        view.findViewById<ImageView>(R.id.break_cat).setImageResource(CAT_DRAWABLES.random())
        updateBreakCountdown(view, remainingMillis)
        view.findViewById<HoldButton>(R.id.move_cat_button).onConfirmed = {
            onConfirmed()
            try {
                context.startActivity(
                    Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                )
            } catch (_: ActivityNotFoundException) {
                Toast.makeText(context, R.string.home_unavailable, Toast.LENGTH_LONG).show()
            } catch (_: SecurityException) {
                Toast.makeText(context, R.string.home_unavailable, Toast.LENGTH_LONG).show()
            } finally {
                hide()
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
            title = context.getString(R.string.app_name)
            if (Build.VERSION.SDK_INT >= 30) {
                fitInsetsTypes = WindowInsets.Type.navigationBars() or WindowInsets.Type.captionBar()
                layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
            } else {
                @Suppress("DEPRECATION")
                flags = flags or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
                layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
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
            context.getString(R.string.break_countdown, seconds / 60L, seconds % 60L)
    }

    override fun hide() {
        val view = overlay ?: return
        overlay = null
        windows.removeViewImmediate(view)
    }

    private companion object {
        const val TAG = "CatOverlayController"
        val CAT_DRAWABLES = intArrayOf(
            R.drawable.cat_tabby,
            R.drawable.cat_calico,
            R.drawable.cat_tuxedo,
            R.drawable.cat_tortoiseshell
        )
    }
}
