package app.catpause

import android.app.Activity
import android.app.AlertDialog
import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.text.InputType
import android.view.View
import android.view.WindowInsets
import android.widget.Button
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast
import java.text.Collator
import java.util.Locale

open class MainActivity : Activity() {
    private lateinit var preferences: PausePreferences
    private lateinit var targetList: LinearLayout
    private lateinit var status: TextView
    private lateinit var usageSettings: Button
    private lateinit var overlaySettings: Button
    private lateinit var updateCard: UpdateCard

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        preferences = PausePreferences(this)
        setContentView(R.layout.settings)
        updateCard = UpdateCard(this, createUpdateSource())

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

        targetList = findViewById(R.id.target_list)
        findViewById<Button>(R.id.target_button).setOnClickListener { addTarget() }
        status = findViewById(R.id.monitoring_status)

        findViewById<Switch>(R.id.monitoring_switch).apply {
            isChecked = preferences.enabled
            setOnCheckedChangeListener { _, enabled ->
                preferences.enabled = enabled
                refresh()
            }
        }
        usageSettings = findViewById<Button>(R.id.usage_settings_button).apply {
            setOnClickListener { openSettings(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)) }
        }
        overlaySettings = findViewById<Button>(R.id.overlay_settings_button).apply {
            setOnClickListener {
                val app = Uri.fromParts("package", packageName, null)
                openSettings(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, app))
            }
        }
    }

    override fun onResume() {
        super.onResume()
        refresh()
        updateCard.onResume()
    }

    override fun onPause() {
        updateCard.onPause()
        super.onPause()
    }

    override fun onDestroy() {
        updateCard.close()
        super.onDestroy()
    }

    internal open fun createUpdateSource(): AppUpdateSource = GitHubUpdates(applicationContext)

    private fun refresh() {
        val limits = preferences.appLimits
        val appNames = limits.keys.associateWith(::appName)
        val collator = Collator.getInstance()
        val sortedApps = limits.keys.sortedWith { a, b ->
            collator.compare(appNames[a] ?: a, appNames[b] ?: b)
        }
        targetList.removeAllViews()
        for (app in sortedApps) {
            val label = appNames[app] ?: app
            val seconds = limits.getValue(app)
            val duration = if (seconds == PausePreferences.HALF_MINUTE_SECONDS) {
                getString(R.string.thirty_seconds)
            } else {
                getString(R.string.minutes, seconds / 60)
            }
            val row = layoutInflater.inflate(R.layout.app_limit_row, targetList, false)
            row.findViewById<Button>(R.id.limit_button).apply {
                text = getString(R.string.app_limit_row, label, duration)
                setOnClickListener { chooseLimit(app, label) }
            }
            row.findViewById<Button>(R.id.remove_target_button).apply {
                contentDescription = getString(R.string.remove_app_description, label)
                setOnClickListener {
                    preferences.removeLimit(app)
                    refresh()
                }
            }
            targetList.addView(row)
        }
        refreshMonitoring(appNames.values.any { it != null })
    }

    private fun refreshMonitoring(hasTargets: Boolean) {
        val usageAllowed = hasUsageAccess()
        val overlayAllowed = Settings.canDrawOverlays(this)
        usageSettings.visibility = if (usageAllowed) View.GONE else View.VISIBLE
        overlaySettings.visibility = if (overlayAllowed) View.GONE else View.VISIBLE

        var message = when {
            !preferences.enabled -> R.string.monitoring_off
            !hasTargets -> R.string.monitoring_needs_target
            !usageAllowed -> R.string.monitoring_needs_usage
            !overlayAllowed -> R.string.monitoring_needs_overlay
            else -> R.string.monitoring_active
        }
        val monitor = Intent(this, UsageMonitorService::class.java)
        if (message == R.string.monitoring_active) {
            try {
                startForegroundService(monitor)
            } catch (_: IllegalStateException) {
                message = R.string.monitoring_start_failed
            } catch (_: SecurityException) {
                message = R.string.monitoring_start_failed
            }
        } else {
            stopService(monitor)
        }
        status.setText(message)
    }

    private fun openSettings(intent: Intent) {
        try {
            startActivity(intent)
        } catch (_: ActivityNotFoundException) {
            Toast.makeText(this, R.string.settings_unavailable, Toast.LENGTH_LONG).show()
        }
    }

    private fun appName(packageName: String): String? {
        return try {
            val info = packageManager.getApplicationInfo(packageName, 0)
            packageManager.getApplicationLabel(info).toString()
        } catch (_: PackageManager.NameNotFoundException) {
            null
        }
    }

    private fun addTarget() {
        val launcherIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val home = packageManager.defaultHomePackage()
        val configured = preferences.appLimits.keys
        val collator = Collator.getInstance()
        val apps = packageManager.queryIntentActivities(launcherIntent, 0)
            .map { it.activityInfo.applicationInfo }
            .filter { it.packageName != packageName && it.packageName != home && it.packageName !in configured }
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
            .setTitle(R.string.add_app)
            .setItems(labels) { dialog, index ->
                val (app, label) = apps[index]
                dialog.dismiss()
                chooseLimit(app, label)
            }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    private fun chooseLimit(app: String, label: String) {
        val field = EditText(this).apply {
            inputType = InputType.TYPE_CLASS_NUMBER
            hint = getString(R.string.limits_hint)
            val seconds = preferences.limitFor(app) ?: PausePreferences.DEFAULT_LIMIT_SECONDS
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
            .setTitle(getString(R.string.app_limit_title, label))
            .setView(container)
            .setPositiveButton(R.string.save, null)
            .setNegativeButton(android.R.string.cancel, null)
            .setNeutralButton(R.string.thirty_seconds) { _, _ ->
                preferences.setLimit(app, PausePreferences.HALF_MINUTE_SECONDS)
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
                preferences.setLimit(app, minutes * 60)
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
