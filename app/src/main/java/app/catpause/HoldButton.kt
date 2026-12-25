package app.catpause

import android.annotation.SuppressLint
import android.content.Context
import android.os.SystemClock
import android.util.AttributeSet
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.widget.Button

internal class HoldButton @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = android.R.attr.buttonStyle
) : Button(context, attrs, defStyleAttr) {
    var onConfirmed: (() -> Unit)? = null

    private var holdStartedAt = 0L
    private val updateProgress = object : Runnable {
        override fun run() {
            if (!isPressed) return
            val elapsed = SystemClock.uptimeMillis() - holdStartedAt
            background.level = (elapsed * FULL_LEVEL / HOLD_MILLIS).toInt().coerceAtMost(FULL_LEVEL)
            if (elapsed < HOLD_MILLIS) postDelayed(this, FRAME_MILLIS)
        }
    }

    private val confirmHold = Runnable {
        val confirmed = isPressed && isShown && isEnabled
        cancelHold()
        if (confirmed) {
            performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
            onConfirmed?.invoke()
        }
    }

    // Confirmation is dispatched only after the entire touch hold.
    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (!isEnabled) {
            cancelHold()
            return false
        }

        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                cancelHold()
                isPressed = true
                holdStartedAt = SystemClock.uptimeMillis()
                postDelayed(updateProgress, FRAME_MILLIS)
                parent?.requestDisallowInterceptTouchEvent(true)
                postDelayed(confirmHold, HOLD_MILLIS)
            }
            MotionEvent.ACTION_MOVE -> {
                if (event.x < 0 || event.x >= width || event.y < 0 || event.y >= height) {
                    cancelHold()
                }
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL, MotionEvent.ACTION_POINTER_DOWN -> {
                cancelHold()
            }
        }
        return true
    }

    override fun setEnabled(enabled: Boolean) {
        if (!enabled && isPressed) cancelHold()
        super.setEnabled(enabled)
    }

    override fun onDetachedFromWindow() {
        cancelHold()
        super.onDetachedFromWindow()
    }

    private fun cancelHold() {
        removeCallbacks(confirmHold)
        removeCallbacks(updateProgress)
        background.level = 0
        if (isPressed) {
            isPressed = false
            parent?.requestDisallowInterceptTouchEvent(false)
        }
    }

    private companion object {
        const val FRAME_MILLIS = 16L
        const val FULL_LEVEL = 10_000
        const val HOLD_MILLIS = 10_000L
    }
}
