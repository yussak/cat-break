package app.catpause.infrastructure

import android.content.Context
import app.catpause.domain.YOUTUBE
import app.catpause.domain.YouTubeRule
import app.catpause.application.SettingsRepository
import app.catpause.application.SettingsRepository.Companion.DEBUG_LIMIT_SECONDS
import app.catpause.application.SettingsRepository.Companion.DEFAULT_LIMIT_SECONDS
import app.catpause.application.SettingsRepository.Companion.MAX_MINUTES
import app.catpause.application.SettingsRepository.Companion.MIN_MINUTES

internal class PausePreferences(context: Context) : SettingsRepository {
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
        val previousDebugLimits = storage.all.filter { (key, value) ->
            key.startsWith(LIMIT_PREFIX) && (value == 5 || value == 10)
        }
        if (previousDebugLimits.isNotEmpty()) {
            val editor = storage.edit()
            previousDebugLimits.keys.forEach { editor.putInt(it, DEBUG_LIMIT_SECONDS) }
            editor.apply()
        }
    }

    override val appLimits: Map<String, Int>
        get() = storage.all.mapNotNull { (key, value) ->
            if (key.startsWith(LIMIT_PREFIX) && value is Int) {
                key.removePrefix(LIMIT_PREFIX) to value
            } else {
                null
            }
        }.toMap()

    override fun limitFor(packageName: String): Int? =
        storage.getInt(LIMIT_PREFIX + packageName, 0).takeIf { it > 0 }

    override fun setLimit(packageName: String, seconds: Int) {
        storage.edit().putInt(LIMIT_PREFIX + packageName, seconds).apply()
    }

    override fun removeTarget(packageName: String) {
        if (packageName == YOUTUBE) youtubeRule = YouTubeRule()
        storage.edit()
            .remove(LIMIT_PREFIX + packageName)
            .remove(ENABLED_PREFIX + packageName)
            .apply()
    }

    override fun isTargetEnabled(packageName: String): Boolean =
        storage.getBoolean(ENABLED_PREFIX + packageName, true)

    override fun setTargetEnabled(packageName: String, enabled: Boolean) {
        storage.edit().putBoolean(ENABLED_PREFIX + packageName, enabled).apply()
    }

    override var enabled: Boolean
        get() = storage.getBoolean("enabled", true)
        set(value) = storage.edit().putBoolean("enabled", value).apply()

    override var landscapeMode: Boolean
        get() = storage.getBoolean(LANDSCAPE_MODE, false)
        set(value) = storage.edit().putBoolean(LANDSCAPE_MODE, value).apply()

    override var focusMode: Boolean
        get() = storage.getBoolean(FOCUS_MODE, false)
        set(value) = storage.edit().putBoolean(FOCUS_MODE, value).apply()

    override var youtubeRule: YouTubeRule
        get() = YouTubeRule(
            storage.getBoolean(YOUTUBE_ENABLED, false),
            storage.getString(YOUTUBE_WORDS, null).orEmpty().lines().filter(String::isNotBlank)
        )
        set(value) {
            storage.edit()
                .putBoolean(YOUTUBE_ENABLED, value.enabled)
                .putString(YOUTUBE_WORDS, value.words.joinToString("\n"))
                .apply()
        }

    companion object {
        const val YOUTUBE_ENABLED = "youtube_enabled"
        const val YOUTUBE_WORDS = "youtube_words"
        const val FOCUS_MODE = "focus_mode"
        const val LANDSCAPE_MODE = "landscape_mode"
        private const val ENABLED_PREFIX = "app_enabled:"
        private const val LIMIT_PREFIX = "app_limit:"
    }
}
