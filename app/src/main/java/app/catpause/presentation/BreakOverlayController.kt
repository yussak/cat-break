package app.catpause.presentation

import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.graphics.PixelFormat
import android.graphics.drawable.Animatable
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
import android.widget.ImageView
import android.widget.TextView
import android.widget.Toast
import app.catpause.HoldButton
import app.catpause.R
import app.catpause.application.BreakOverlay
import app.catpause.domain.MonitorStateMachine

internal class BreakOverlayController(
    private val context: Context,
    focusMode: Boolean,
    var landscapeMode: Boolean
) : BreakOverlay {
    var focusMode = focusMode
        set(value) {
            field = value
            overlay?.findViewById<HoldButton>(R.id.move_cat_button)?.applyFocusMode(value)
        }

    private fun HoldButton.applyFocusMode(enabled: Boolean) {
        isEnabled = !enabled // Disabling also cancels a hold already in progress.
        visibility = if (enabled) View.GONE else View.VISIBLE
    }

    private val overlayContext by lazy { createOverlayContext() }
    private val windows by lazy { overlayContext.getSystemService(WindowManager::class.java) }
    private var overlay: View? = null
    private val scenes = CatScenes()
    private val landscapes = LandscapeScenes()

    private fun createOverlayContext(): Context {
        if (Build.VERSION.SDK_INT < 30) return context
        val display = context.getSystemService(DisplayManager::class.java).getDisplay(Display.DEFAULT_DISPLAY)
            ?: return context
        return context.createDisplayContext(display)
            .createWindowContext(WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY, null)
    }

    override fun show(remainingMillis: Long, endsAt: Long, onConfirmed: () -> Unit) {
        overlay?.let { view ->
            updateBreak(view, remainingMillis, endsAt)
            return
        }
        val theme = ContextThemeWrapper(overlayContext, R.style.Theme_CatPause)
        // WindowManager supplies the root layout parameters when it attaches the overlay.
        @SuppressLint("InflateParams")
        val view = LayoutInflater.from(theme).inflate(R.layout.pause_overlay, null)
        view.accessibilityPaneTitle = context.getString(R.string.app_name)
        val button = view.findViewById<HoldButton>(R.id.move_cat_button)
        button.applyFocusMode(focusMode)
        button.onConfirmed = {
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
                fitInsetsTypes = WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout()
            }
        }
        try {
            windows.addView(view, params)
            overlay = view
            updateBreak(view, remainingMillis, endsAt)
        } catch (error: WindowManager.BadTokenException) {
            Log.w(TAG, "Unable to show the break overlay", error)
        } catch (error: WindowManager.InvalidDisplayException) {
            Log.w(TAG, "Unable to show the break overlay", error)
        } catch (error: SecurityException) {
            Log.w(TAG, "Unable to show the break overlay", error)
        }
    }

    private fun updateBreak(view: View, remainingMillis: Long, endsAt: Long) {
        val photo = view.findViewById<ImageView>(R.id.break_landscape)
        val countdown = view.findViewById<TextView>(R.id.break_countdown)
        if (landscapeMode != (photo.visibility == View.VISIBLE)) {
            val cat = view.findViewById<ImageView>(R.id.break_cat)
            clearFade(view)
            (cat.drawable as? Animatable)?.stop()
            cat.setImageDrawable(null)
            cat.tag = null
            view.findViewById<View>(R.id.cat_stage).visibility = if (landscapeMode) View.GONE else View.VISIBLE
            photo.visibility = if (landscapeMode) View.VISIBLE else View.GONE
            photo.setImageDrawable(null)
            photo.tag = null
            countdown.setTextColor(context.getColor(if (landscapeMode) android.R.color.white else R.color.text))
            if (landscapeMode) {
                val dp = countdown.resources.displayMetrics.density
                countdown.setShadowLayer(3f * dp, 0f, dp, 0x99000000.toInt())
            } else {
                countdown.setShadowLayer(0f, 0f, 0f, 0)
            }
            view.findViewById<HoldButton>(R.id.move_cat_button).setText(
                if (landscapeMode) R.string.end_break else R.string.move_cat
            )
        }
        if (landscapeMode) {
            if (photo.tag != endsAt) {
                photo.setImageResource(landscapes.drawable(endsAt))
                photo.tag = endsAt
            }
        } else {
            updateCat(view, remainingMillis, endsAt)
        }
        val seconds = (remainingMillis + 999L) / 1_000L
        countdown.text =
            context.getString(R.string.break_countdown, seconds / 60L, seconds % 60L)
    }

    private fun updateCat(view: View, remainingMillis: Long, endsAt: Long) {
        val image = view.findViewById<ImageView>(R.id.break_cat)
        val motion = ValueAnimator.areAnimatorsEnabled()
        val elapsed = MonitorStateMachine.BREAK_MILLIS - remainingMillis
        val resource = scenes.drawable(endsAt, elapsed, motion)
        if (image.tag != resource) {
            clearFade(view)
            val outgoing = image.drawable
            (outgoing as? Animatable)?.stop()
            image.setImageResource(resource)
            image.tag = resource
            (image.drawable as? Animatable)?.start()
            if (motion && outgoing is Animatable) {
                // Fade the old frame and its opaque background together over the new cat.
                val previous = view.findViewById<ImageView>(R.id.previous_cat)
                previous.setImageDrawable(outgoing)
                previous.alpha = 1f
                previous.visibility = View.VISIBLE
                previous.animate().alpha(0f).setDuration(600L).withEndAction {
                    previous.visibility = View.GONE
                    previous.setImageDrawable(null)
                }.start()
            }
        }
    }

    private fun clearFade(view: View) {
        val previous = view.findViewById<ImageView>(R.id.previous_cat)
        previous.animate().cancel()
        previous.visibility = View.GONE
        previous.setImageDrawable(null)
    }

    override fun hide() {
        val view = overlay ?: return
        overlay = null
        clearFade(view)
        (view.findViewById<ImageView>(R.id.break_cat).drawable as? Animatable)?.stop()
        windows.removeViewImmediate(view)
    }

    private companion object {
        const val TAG = "BreakOverlayController"
    }
}
