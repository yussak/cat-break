package app.catpause.e2e;

import android.app.Activity;
import android.os.Bundle;
import android.view.Gravity;
import android.widget.Button;
import android.widget.FrameLayout;

// Runs in the test APK's own process and uses only framework classes.
public final class TargetActivity extends Activity {
    private int count;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        Button counter = new Button(this);
        counter.setText(counterText(count));
        counter.setOnClickListener(view -> {
            count++;
            counter.setText(counterText(count));
        });

        FrameLayout content = new FrameLayout(this);
        content.addView(counter, new FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.WRAP_CONTENT,
            FrameLayout.LayoutParams.WRAP_CONTENT,
            Gravity.CENTER
        ));
        setContentView(content);
    }

    static String counterText(int count) {
        return "Test count: " + count;
    }
}
