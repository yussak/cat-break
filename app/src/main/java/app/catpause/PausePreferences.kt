package app.catpause

import android.content.Context

internal class PausePreferences(context: Context) {
    val storage = context.getSharedPreferences("monitoring", Context.MODE_PRIVATE)

    var target: String?
        get() = storage.getString("target", null)
        set(value) = storage.edit().putString("target", value).apply()

    var minutes: Int
        get() = storage.getInt("minutes", 5).coerceIn(MIN_MINUTES, MAX_MINUTES)
        set(value) = storage.edit().putInt("minutes", value).apply()

    var enabled: Boolean
        get() = storage.getBoolean("enabled", true)
        set(value) = storage.edit().putBoolean("enabled", value).apply()

    companion object {
        const val MIN_MINUTES = 1
        const val MAX_MINUTES = 1_440
    }
}
