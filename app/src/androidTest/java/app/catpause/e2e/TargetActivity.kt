package app.catpause.e2e

import android.app.Activity
import android.os.Bundle
import android.view.Gravity
import android.widget.Button
import android.widget.FrameLayout

class TargetActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        var count = 0
        val counter = Button(this).apply {
            text = counterText(count)
            setOnClickListener {
                count += 1
                text = counterText(count)
            }
        }
        val content = FrameLayout(this).apply {
            addView(counter, FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT,
                FrameLayout.LayoutParams.WRAP_CONTENT,
                Gravity.CENTER
            ))
        }
        setContentView(content)
    }

    companion object {
        fun counterText(count: Int) = "Test count: $count"
    }
}
