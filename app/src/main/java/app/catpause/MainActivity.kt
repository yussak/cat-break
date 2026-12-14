package app.catpause

import android.accessibilityservice.AccessibilityServiceInfo
import android.app.Activity
import android.app.AlertDialog
import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.text.InputType
import android.view.WindowInsets
import android.view.accessibility.AccessibilityManager
import android.widget.Button
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ScrollView
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast
import java.text.Collator
import java.util.Locale

class MainActivity : Activity() {
    private lateinit var preferences: PausePreferences
    private lateinit var targetButton: Button
    private lateinit var limitButton: Button
    private lateinit var status: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        preferences = PausePreferences(this)
        setContentView(R.layout.settings)

        val root = findViewById<ScrollView>(R.id.settings_root)
        if (Build.VERSION.SDK_INT >= 30) {
            if (Build.VERSION.SDK_INT < 35) {
                @Suppress("DEPRECATION")
                window.setDecorFitsSystemWindows(false)
            }
            root.setOnApplyWindowInsetsListener { view, insets ->
                val safeArea = insets.getInsets(
                    WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout()
                )
                view.setPadding(safeArea.left, safeArea.top, safeArea.right, safeArea.bottom)
                insets
            }
        }

        targetButton = findViewById(R.id.target_button)
        targetButton.setOnClickListener { chooseTarget() }
        limitButton = findViewById(R.id.limit_button)
        limitButton.setOnClickListener { chooseLimit() }
        status = findViewById(R.id.monitoring_status)

        findViewById<Switch>(R.id.monitoring_switch).apply {
            isChecked = preferences.enabled
            setOnCheckedChangeListener { _, enabled ->
                preferences.enabled = enabled
                refresh()
            }
        }
        findViewById<Button>(R.id.accessibility_button).setOnClickListener {
            try {
                startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
            } catch (_: ActivityNotFoundException) {
                Toast.makeText(this, R.string.settings_unavailable, Toast.LENGTH_LONG).show()
            }
        }
    }

    override fun onResume() {
        super.onResume()
        refresh()
    }

    private fun refresh() {
        val target = preferences.target?.let { packageName ->
            try {
                val info = packageManager.getApplicationInfo(packageName, 0)
                packageManager.getApplicationLabel(info).toString()
            } catch (_: PackageManager.NameNotFoundException) {
                null
            }
        }
        targetButton.text = target ?: getString(R.string.choose_app)
        val seconds = preferences.limitSeconds
        limitButton.text = if (seconds == PausePreferences.HALF_MINUTE_SECONDS) {
            getString(R.string.thirty_seconds)
        } else {
            getString(R.string.minutes, seconds / 60)
        }
        status.setText(
            when {
                !preferences.enabled -> R.string.monitoring_off
                target == null -> R.string.monitoring_needs_target
                !serviceEnabled() -> R.string.monitoring_needs_service
                else -> R.string.monitoring_active
            }
        )
    }

    private fun serviceEnabled(): Boolean {
        val service = ComponentName(this, CatPauseService::class.java)
        val manager = getSystemService(AccessibilityManager::class.java)
        return manager.getEnabledAccessibilityServiceList(
            AccessibilityServiceInfo.FEEDBACK_ALL_MASK
        ).any {
            val info = it.resolveInfo.serviceInfo
            ComponentName(info.packageName, info.name) == service
        }
    }

    private fun chooseTarget() {
        val launcherIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val home = packageManager.defaultHomePackage()
        val collator = Collator.getInstance()
        val apps = packageManager.queryIntentActivities(launcherIntent, 0)
            .map { it.activityInfo.applicationInfo }
            .filter { it.packageName != packageName && it.packageName != home }
            .distinctBy { it.packageName }
            .map { it.packageName to packageManager.getApplicationLabel(it).toString() }
            .sortedWith { a, b -> collator.compare(a.second, b.second) }

        if (apps.isEmpty()) {
            Toast.makeText(this, R.string.installed_apps_empty, Toast.LENGTH_LONG).show()
            return
        }

        val labelCounts = apps.groupingBy { it.second }.eachCount()
        val labels = apps.map { (id, label) ->
            if (labelCounts.getValue(label) > 1) "$label ($id)" else label
        }.toTypedArray()
        AlertDialog.Builder(this)
            .setTitle(R.string.target_label)
            .setSingleChoiceItems(labels, apps.indexOfFirst { it.first == preferences.target }) { dialog, index ->
                preferences.target = apps[index].first
                refresh()
                dialog.dismiss()
            }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    private fun chooseLimit() {
        val field = EditText(this).apply {
            inputType = InputType.TYPE_CLASS_NUMBER
            hint = getString(R.string.limits_hint)
            val seconds = preferences.limitSeconds
            if (seconds != PausePreferences.HALF_MINUTE_SECONDS) {
                setText(String.format(Locale.getDefault(), "%d", seconds / 60))
            }
            selectAll()
        }
        val container = FrameLayout(this).apply {
            val padding = (24 * resources.displayMetrics.density).toInt()
            setPadding(padding, 0, padding, 0)
            addView(field)
        }
        val dialog = AlertDialog.Builder(this)
            .setTitle(R.string.limit_label)
            .setView(container)
            .setPositiveButton(R.string.save, null)
            .setNegativeButton(android.R.string.cancel, null)
            .setNeutralButton(R.string.thirty_seconds) { _, _ ->
                preferences.limitSeconds = PausePreferences.HALF_MINUTE_SECONDS
                refresh()
            }
            .create()
        dialog.setOnShowListener {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                val minutes = field.text.toString().toIntOrNull()
                if (minutes == null || minutes !in PausePreferences.MIN_MINUTES..PausePreferences.MAX_MINUTES) {
                    field.error = getString(R.string.invalid_minutes)
                    return@setOnClickListener
                }
                preferences.limitSeconds = minutes * 60
                refresh()
                dialog.dismiss()
            }
        }
        dialog.show()
    }
}

internal fun PackageManager.defaultHomePackage(): String? {
    val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
    return resolveActivity(intent, PackageManager.MATCH_DEFAULT_ONLY)?.activityInfo?.packageName
        ?.takeUnless { it == "android" }
}
