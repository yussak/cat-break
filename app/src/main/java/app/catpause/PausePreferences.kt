package app.catpause

import android.content.Context

internal class PausePreferences(context: Context) {
    val storage = context.getSharedPreferences("monitoring", Context.MODE_PRIVATE)

    init {
        val previousTarget = storage.getString("target", null)
        if (previousTarget != null) {
            val minutes = storage.getInt("minutes", DEFAULT_LIMIT_SECONDS / 60)
                .coerceIn(MIN_MINUTES, MAX_MINUTES)
            val seconds = storage.getInt("limit_seconds", minutes * 60)
            storage.edit()
                .putInt(LIMIT_PREFIX + previousTarget, seconds)
                .remove("target")
                .remove("limit_seconds")
                .remove("minutes")
                .apply()
        }
    }

    val appLimits: Map<String, Int>
        get() = storage.all.mapNotNull { (key, value) ->
            if (key.startsWith(LIMIT_PREFIX) && value is Int) {
                key.removePrefix(LIMIT_PREFIX) to value
            } else {
                null
            }
        }.toMap()

    fun limitFor(packageName: String): Int? =
        storage.getInt(LIMIT_PREFIX + packageName, 0).takeIf { it > 0 }

    fun setLimit(packageName: String, seconds: Int) {
        storage.edit().putInt(LIMIT_PREFIX + packageName, seconds).apply()
    }

    fun removeLimit(packageName: String) {
        storage.edit().remove(LIMIT_PREFIX + packageName).apply()
    }

    var enabled: Boolean
        get() = storage.getBoolean("enabled", true)
        set(value) = storage.edit().putBoolean("enabled", value).apply()

    companion object {
        private const val LIMIT_PREFIX = "app_limit:"
        const val DEBUG_LIMIT_SECONDS = 5
        const val DEFAULT_LIMIT_SECONDS = 5 * 60
        const val HALF_MINUTE_SECONDS = 30
        const val MIN_MINUTES = 1
        const val MAX_MINUTES = 1_440
    }
}
