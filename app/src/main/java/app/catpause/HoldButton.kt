package app.catpause

import android.annotation.SuppressLint
import android.content.Context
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

    override fun onDetachedFromWindow() {
        cancelHold()
        super.onDetachedFromWindow()
    }

    private fun cancelHold() {
        removeCallbacks(confirmHold)
        if (isPressed) {
            isPressed = false
            parent?.requestDisallowInterceptTouchEvent(false)
        }
    }

    private companion object {
        const val HOLD_MILLIS = 5_000L
    }
}
